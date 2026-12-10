package com.example.wallet.account;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import com.example.wallet.ledger.LedgerEntryRepository;
import com.example.wallet.ledger.LedgerEntryResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 我自己這邊（網頁端）用的帳戶功能：開戶、查餘額、列帳戶、查交易明細。
 * 和 AccountService（給組員、會動錢）刻意分開：這個類別完全不會改餘額，
 * 而且不論 Profile 是什麼都存在，網頁端的查詢永遠讀真實資料。
 *
 * 每個方法都明確傳入 userId（由 Controller 從 CurrentUser 取得），
 * 好處是它不依賴 SecurityContext，測試時直接傳數字就能測。
 */
@Service
public class AccountManagementService {

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    // 建構子注入（依賴注入 DI）：不用自己 new，Spring 會把需要的 Bean 傳進來。
    public AccountManagementService(AccountRepository accountRepository,
                                    LedgerEntryRepository ledgerEntryRepository) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /** 開戶：餘額固定 0，使用者無法指定。同一位使用者的帳戶名稱不可重複（不同使用者可以同名）。 */
    @Transactional
    public AccountResponse open(Long userId, String name) {
        String trimmed = name.trim();
        // 先檢查，能給使用者友善的錯誤訊息
        if (accountRepository.existsByUserIdAndName(userId, trimmed)) {
            throw new BusinessException(ErrorCode.ACCOUNT_NAME_TAKEN);
        }
        try {
            // saveAndFlush：立刻送出 INSERT，唯一鍵衝突才會在這裡丟出，我們才接得到
            Account saved = accountRepository.saveAndFlush(Account.open(userId, trimmed));
            return AccountResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            // 同一位使用者同時開兩個同名帳戶：都通過上面的檢查，但資料庫唯一鍵 uk_account_user_name 只讓一個成功
            throw new BusinessException(ErrorCode.ACCOUNT_NAME_TAKEN);
        }
    }

    /** 列出這位使用者的所有帳戶。readOnly = true：只讀交易，可略微優化，也防止誤寫。 */
    @Transactional(readOnly = true)
    public List<AccountResponse> list(Long userId) {
        return accountRepository.findByUserIdOrderByIdAsc(userId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public BalanceResponse getBalance(Long userId, Long accountId) {
        Account account = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND)); // 不存在或不是你的
        return BalanceResponse.from(account);
    }

    /** 查交易明細：回傳最新的 limit 筆（新到舊）。 */
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getTransactions(Long userId, Long accountId, int limit) {
        // 先確認帳戶是自己的，才讓他看明細
        accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
        // 限制範圍 1~100，避免有人傳 limit=1000000 把資料庫拖垮
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        return ledgerEntryRepository
                .findByAccountIdOrderByIdDesc(accountId, PageRequest.of(0, safeLimit)) // 第 0 頁、每頁 safeLimit 筆
                .stream()
                .map(LedgerEntryResponse::from) // 每個 Entity 轉成 DTO
                .toList();
    }
}
