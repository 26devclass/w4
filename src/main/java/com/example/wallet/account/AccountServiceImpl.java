package com.example.wallet.account;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import com.example.wallet.ledger.EntryDirection;
import com.example.wallet.ledger.EntryRules;
import com.example.wallet.ledger.LedgerEntry;
import com.example.wallet.ledger.LedgerEntryRepository;
import com.example.wallet.transfer.Transfer;
import com.example.wallet.transfer.TransferRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * AccountService 的真正實作：withdraw / deposit 在這裡「動錢 + 記雙分錄 + 擋重複」。
 *
 * 複式記帳：每次 withdraw / deposit，錢是在「使用者帳戶」和「SYSTEM 帳戶」之間移動，兩邊各一筆分錄：
 *   withdraw （買股票、繳房貸）：使用者帳戶 WITHDRAW（減少）、SYSTEM DEPOSIT（增加）
 *   deposit（賣股票、賣房收益）：SYSTEM WITHDRAW（減少）、使用者帳戶 DEPOSIT（增加）
 * 所以全系統所有帳戶餘額加總永遠是 0，借貸總額永遠相等 —— 這就是對帳的基準。
 *
 * @Profile("!fake-account")：只有「沒有啟用 fake-account」時才建立這個 Bean。
 * 兩個實作同時存在會讓 Spring 不知道要注入哪個，所以用 Profile 讓它們二選一。
 */
@Service
@Profile("!fake-account")
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;
    private final AccountLocker accountLocker;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public AccountServiceImpl(AccountRepository accountRepository,
                              AccountLocker accountLocker,
                              TransferRepository transferRepository,
                              LedgerEntryRepository ledgerEntryRepository) {
        this.accountRepository = accountRepository;
        this.accountLocker = accountLocker;
        this.transferRepository = transferRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /**
     * @Transactional 預設的傳播行為是 REQUIRED：
     *   - 呼叫者「已經有交易」→ 加入它（同一個交易，一起 commit 或一起 rollback）
     *   - 呼叫者「沒有交易」→ 自己開一個新的
     * 這就是組員的「建立買單」與我的「扣款」能放進同一個交易的原因。
     *
     * isolation = READ_COMMITTED：只在「我是最外層、自己開交易」時生效；
     * 加入別人的交易時，隔離級別沿用對方的（Spring 預設不檢查不一致）。
     * 即使組員的交易是 MySQL 預設的 REPEATABLE READ，也不會算錯錢：
     * 我讀餘額一律走 AccountLocker（FOR UPDATE + refresh，當前讀取），永遠讀到最新已提交的值；
     * 萬一重複檢查因快照而漏看，資料庫的唯一鍵 uk_ledger_idem 還是會擋下。
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void withdraw(long userId, long accountId, BigDecimal amount, String refType, String refId) {
        apply(userId, accountId, amount, refType, refId, EntryDirection.WITHDRAW);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deposit(long userId, long accountId, BigDecimal amount, String refType, String refId) {
        apply(userId, accountId, amount, refType, refId, EntryDirection.DEPOSIT);
    }

    /**
     * withdraw 與 deposit 只差「方向」，流程相同，所以共用一個私有方法。
     * @param direction 站在「使用者帳戶」的角度：WITHDRAW = 使用者的錢減少，DEPOSIT = 使用者的錢增加
     */
    private void apply(long userId, long accountId, BigDecimal amount, String refType, String refId,
                       EntryDirection direction) {

        // ① 輸入檢查（金額、refType、refId）。不碰資料庫，先擋掉明顯的錯誤
        EntryRules.validate(amount, refType, refId, direction);

        // ② 鎖定「使用者帳戶」與「SYSTEM 帳戶」，依 id 由小到大加鎖（避免兩個交易互相等待造成死鎖）。
        //    使用者帳戶的查詢條件含 userId：不是這位使用者的就查不到 → ACCOUNT_NOT_FOUND
        //    （userId 由呼叫端傳入；Service 不讀取登入狀態，所以排程與單元測試都能直接呼叫）
        Long systemId = accountLocker.systemAccountId();
        Account user;
        Account system;
        if (systemId < accountId) {
            system = accountLocker.lockById(systemId);
            user = accountLocker.lockOwned(accountId, userId);
        } else {
            user = accountLocker.lockOwned(accountId, userId);
            system = accountLocker.lockById(systemId);
        }

        // ③ 冪等檢查，一定要在「鎖定之後」：同一張單同時送兩次，後到的會卡在 ② 等前一個 commit，
        //    等它拿到鎖，前一筆已經存在，這裡就查得到。檢查的是「使用者那一側」的分錄。
        Optional<LedgerEntry> existing = ledgerEntryRepository
                .findByAccountIdAndRefTypeAndRefIdAndDirection(user.getId(), refType, refId, direction);
        if (existing.isPresent()) {
            // 金額一樣 → 視為重送，直接當作成功（不再動錢）。BigDecimal 比大小要用 compareTo
            if (existing.get().getAmount().compareTo(amount) == 0) {
                return;
            }
            // 同一張單、金額卻不同 → 不是重送，是呼叫端的 bug，拒絕
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
        }

        // ④ 業務規則：凍結的帳戶不能動；扣款時餘額要夠
        if (user.isFrozen()) {
            throw new BusinessException(ErrorCode.ACCOUNT_FROZEN);
        }
        if (direction == EntryDirection.WITHDRAW && user.getBalance().compareTo(amount) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        }

        // ⑤ 決定這筆資金移動的方向：誰是轉出方、誰是轉入方
        boolean userPays = (direction == EntryDirection.WITHDRAW);
        Account from = userPays ? user : system;
        Account to = userPays ? system : user;

        // ⑥ 改兩邊的餘額（只改記憶體裡的物件，交易結束時 Hibernate 會自動送出 UPDATE，稱為 dirty checking）
        from.withdraw(amount);
        to.deposit(amount);

        // ⑦ 寫主檔 + 雙分錄。save 後（IDENTITY）id 會立刻產生，分錄要用。
        //    使用者側 ref_id = 組員傳進來的單號（唯一鍵靠它擋重複）；
        //    SYSTEM 側 ref_id = 交易序號（不同使用者可能用相同單號，SYSTEM 側不能共用）。
        //    若 ③ 因為快照漏看了重複，這裡 INSERT 會違反唯一鍵而丟 DataIntegrityViolationException，
        //    整個交易 rollback，錢不會被動到兩次。
        Transfer transfer = transferRepository.save(Transfer.forLedger(from.getId(), to.getId(), amount));
        EntryDirection systemDirection = userPays ? EntryDirection.DEPOSIT : EntryDirection.WITHDRAW;

        ledgerEntryRepository.save(new LedgerEntry(transfer.getId(), transfer.getTransferNo(),
                user.getId(), direction, amount, user.getBalance(), refType, refId));
        ledgerEntryRepository.save(new LedgerEntry(transfer.getId(), transfer.getTransferNo(),
                system.getId(), systemDirection, amount, system.getBalance(), refType, transfer.getTransferNo()));
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getBalance(long userId, long accountId) {
        return accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND))
                .getBalance();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountSummary> listAccounts(long userId) {
        return accountRepository.findByUserIdOrderByIdAsc(userId).stream()
                .map(AccountSummary::from)
                .toList();
    }
}
