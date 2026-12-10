package com.example.wallet.transfer;

import com.example.wallet.account.Account;
import com.example.wallet.account.AccountLocker;
import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import com.example.wallet.ledger.EntryDirection;
import com.example.wallet.ledger.LedgerEntry;
import com.example.wallet.ledger.LedgerEntryRepository;
import com.example.wallet.ledger.RefType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 轉帳核心邏輯：把錢從「我的一個帳戶」轉到「我的另一個帳戶」（例如活存 → 證券交割戶）。
 * 轉帳是我自己的功能，不走 AccountService（那是給組員的）。
 * 但流水帳的寫法與規則（鎖、雙分錄、balance_after）和 withdraw / deposit 一致。
 */
@Service
public class TransferService {

    private final AccountLocker accountLocker;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public TransferService(AccountLocker accountLocker,
                           TransferRepository transferRepository,
                           LedgerEntryRepository ledgerEntryRepository) {
        this.accountLocker = accountLocker;
        this.transferRepository = transferRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /**
     * @param userId 發出請求的登入者。兩個帳戶都必須是他的，否則視為「帳戶不存在」。
     *               （Controller 傳入 CurrentUser.id()；明確傳參數，測試才不用模擬登入）
     *
     * @Transactional：整個方法是「一個資料庫交易」，要嘛全部成功 commit，要嘛任何一步丟出
     * RuntimeException 就全部 rollback。這就是「不會只扣不入」的保證（原子性）。
     *
     * isolation = READ_COMMITTED（讀已提交）：
     *   隔離級別決定「同時執行的交易彼此看得到對方多少」。
     *   MySQL 預設是 REPEATABLE READ；我們明確指定 READ_COMMITTED，
     *   因為轉帳的正確性靠「悲觀鎖」保證，不需要更強的隔離。
     *   不用 SERIALIZABLE（最嚴格）：它會把所有讀取也加鎖，併發效能大幅下降、更容易死鎖。
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResponse transfer(Long userId, TransferRequest req) {

        // ① 基本檢查：不能自己轉給自己
        if (req.fromAccountId().equals(req.toAccountId())) {
            throw new BusinessException(ErrorCode.SAME_ACCOUNT);
        }

        // ② 依 id「由小到大」鎖定兩個帳戶（SELECT ... FOR UPDATE）。
        //    為什麼要排序？假設 A→B 與 B→A 同時發生：
        //      沒排序：交易1 鎖 A 等 B；交易2 鎖 B 等 A → 互相等待 = 死鎖。
        //      有排序：兩邊都先鎖 id 小的 → 後來的只會排隊等，不會死鎖。
        //    查詢條件含 userId：只要有一個帳戶不是這位使用者的，就會查不到 → ACCOUNT_NOT_FOUND
        Long firstId = Math.min(req.fromAccountId(), req.toAccountId());
        Long secondId = Math.max(req.fromAccountId(), req.toAccountId());
        //    （AccountLocker 在鎖到之後會 refresh，確保讀到最新餘額，原因見該類別的說明）
        Account first = accountLocker.lockOwned(firstId, userId);
        Account second = accountLocker.lockOwned(secondId, userId);

        // 鎖定的順序是 first/second，要再對回「轉出 / 轉入」
        Account from = first.getId().equals(req.fromAccountId()) ? first : second;
        Account to = (from == first) ? second : first;

        // ③ 冪等檢查。這一步一定要放在「鎖定之後」：
        //    若兩個相同 key 的請求同時到達，後到的會卡在 ② 等前一個 commit；
        //    等它拿到鎖時，前一筆已經存在，這裡就查得到，直接回傳舊結果，不會轉兩次。
        Optional<Transfer> existing = transferRepository
                .findByFromAccountIdAndIdempotencyKey(from.getId(), req.idempotencyKey());
        if (existing.isPresent()) {
            Transfer old = existing.get();
            // 同一個 key 卻帶不同內容 → 不是重送，是前端 bug 或惡意，拒絕。
            // BigDecimal 比較大小要用 compareTo（equals 會連小數位數一起比：10.0 ≠ 10.00）。
            boolean sameContent = old.getToAccountId().equals(to.getId())
                    && old.getAmount().compareTo(req.amount()) == 0;
            if (!sameContent) {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            return TransferResponse.of(old, true);
        }

        // ④ 業務規則檢查（任何一項不過就丟例外 → 整個交易 rollback）
        //    SYSTEM 帳戶不可作為轉出方，否則任何人都能無限印鈔。
        //    （SYSTEM 屬於 system 使用者，一般登入者在 ② 本來就鎖不到它，這裡是第二道防線）
        if (from.isSystem() || to.isSystem()) {
            throw new BusinessException(ErrorCode.TRANSFER_NOT_ALLOWED);
        }
        if (from.isFrozen() || to.isFrozen()) {
            throw new BusinessException(ErrorCode.ACCOUNT_FROZEN);
        }
        if (from.getBalance().compareTo(req.amount()) < 0) { // 餘額 < 轉帳金額
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        }

        // ⑤ 扣款 + 入帳（只是改記憶體中的物件，交易結束時 Hibernate 會自動送出 UPDATE，稱為 dirty checking）
        from.withdraw(req.amount());
        to.deposit(req.amount());

        // ⑥ 寫轉帳主檔。save 後（IDENTITY）id 會立刻產生，下面的分錄要用。
        Transfer transfer = transferRepository.save(
                new Transfer(req.idempotencyKey(), from.getId(), to.getId(), req.amount()));

        // ⑦ 寫雙分錄：轉出方 WITHDRAW、轉入方 DEPOSIT（ref_type 都是 TRANSFER，ref_id 是交易序號），並記錄變動後的餘額
        ledgerEntryRepository.save(new LedgerEntry(transfer.getId(), transfer.getTransferNo(),
                from.getId(), EntryDirection.WITHDRAW, req.amount(), from.getBalance(),
                RefType.TRANSFER, transfer.getTransferNo()));
        ledgerEntryRepository.save(new LedgerEntry(transfer.getId(), transfer.getTransferNo(),
                to.getId(), EntryDirection.DEPOSIT, req.amount(), to.getBalance(),
                RefType.TRANSFER, transfer.getTransferNo()));

        // ⑧ 方法正常結束 → Spring 自動 commit，鎖在此時釋放
        return TransferResponse.of(transfer, false);
    }
}
