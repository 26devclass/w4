package com.example.wallet.account;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * 鎖定帳戶的共用小工具（轉帳與 withdraw / deposit 都用它）。
 *
 * 為什麼不直接呼叫 repository 的 FOR UPDATE 查詢就好，還要多一步 refresh？
 *   Hibernate 在同一個交易裡有「一級快取」（persistence context）：同一列只會有一個 Java 物件。
 *   如果組員的交易在呼叫 withdraw 之前，已經用 listMyAccounts() 之類載入過這個帳戶，
 *   之後 FOR UPDATE 雖然會等到別人 commit，但 Hibernate 會「沿用先前載入的舊物件」，
 *   餘額就是舊的 → 用舊餘額計算，會把別人剛扣的錢蓋掉（遺失更新）。
 *   所以鎖到之後，再 refresh 一次（同樣帶鎖，是「當前讀取」），保證拿到最新餘額。
 *   代價是多一次查詢；換來的是不管組員怎麼寫交易，帳都不會錯。
 *
 * 必須在交易內呼叫（鎖只在交易內有意義）。
 */
@Component
public class AccountLocker {

    private final AccountRepository accountRepository;

    // EntityManager：JPA 的底層入口，可以做 refresh 這類 repository 沒提供的操作
    @PersistenceContext
    private EntityManager entityManager;

    public AccountLocker(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    /** 鎖定「屬於這位使用者」的帳戶。不存在或不是他的，一律當作不存在。 */
    public Account lockOwned(Long accountId, Long userId) {
        Account account = accountRepository.findByIdAndUserIdForUpdate(accountId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
        return account;
    }

    /** 鎖定指定 id 的帳戶（不檢查擁有者）。只給程式內部鎖 SYSTEM 帳戶，不可用使用者傳入的 id 呼叫。 */
    public Account lockById(Long accountId) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND));
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
        return account;
    }

    /**
     * SYSTEM 帳戶的 id。用「只查 id」的查詢，不載入 Entity（載入了就會進一級快取，
     * 之後再鎖定時就會踩到上面說的舊物件問題）。找不到代表種子資料沒套用，是環境錯誤，不是使用者的錯。
     */
    public Long systemAccountId() {
        return accountRepository.findIdsByType(AccountType.SYSTEM).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("找不到 SYSTEM 帳戶，請確認 Flyway V3 種子資料已套用"));
    }
}
