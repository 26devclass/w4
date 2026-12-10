package com.example.wallet.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Repository：存取資料庫的介面。只要「宣告」方法，Spring Data 會在啟動時自動產生實作。
 * 繼承 JpaRepository<Account, Long>（Entity 型別, 主鍵型別）就自帶 save、findById、existsById、count…
 *
 * 重點：凡是「由使用者操作」的查詢，條件都同時帶 id 與 userId。
 * 這樣「別人的帳戶」在查詢階段就查不到，不可能因為漏寫一行檢查而讓使用者動到別人的錢。
 */
public interface AccountRepository extends JpaRepository<Account, Long> {

    /** 衍生查詢：WHERE user_id = ? ORDER BY id ASC。列出某位使用者的所有帳戶。 */
    List<Account> findByUserIdOrderByIdAsc(Long userId);

    /** 衍生查詢：SELECT COUNT(*) > 0 WHERE user_id = ? AND name = ?。開戶時檢查同一位使用者是否已有同名帳戶。 */
    boolean existsByUserIdAndName(Long userId, String name);

    /** 衍生查詢：WHERE id = ? AND user_id = ?。帳戶不存在、或不屬於這位使用者，都回空。 */
    Optional<Account> findByIdAndUserId(Long id, Long userId);

    /**
     * 悲觀鎖查詢：實際執行 SELECT ... FOR UPDATE。
     * 把這一列「鎖住」，其他交易想鎖同一列（或改它）就必須等到我們 commit/rollback。
     * 同時限定 userId：別人的帳戶查不到，也就鎖不到。
     * @Query 裡寫的是 JPQL（針對 Entity 的查詢語言：from Account，不是表名 account）。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id and a.userId = :userId")
    Optional<Account> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    /** 某種類型帳戶的 id（找 SYSTEM 帳戶用）。只回傳 id、不載入 Entity，原因見 AccountLocker。 */
    @Query("select a.id from Account a where a.type = :type order by a.id")
    List<Long> findIdsByType(@Param("type") AccountType type);

    /** 鎖定任一帳戶（不限擁有者）。只給程式內部鎖 SYSTEM 帳戶用，絕不能用在「使用者傳進來的 id」。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);

    /** 全系統所有帳戶（含 SYSTEM 的負數）餘額總和，正常應為 0（對帳用）。 */
    @Query("select sum(a.balance) from Account a")
    BigDecimal sumAllBalances();

    /** 某位使用者所有帳戶的餘額總和（對帳用）。沒有任何帳戶時 SUM 會是 null，由 Service 處理。 */
    @Query("select sum(a.balance) from Account a where a.userId = :userId")
    BigDecimal sumBalancesByUserId(@Param("userId") Long userId);

    /**
     * 找出「帳戶餘額 ≠ 流水帳累計」的帳戶 id（對帳的核心公式）：
     *   帳戶餘額 = Σ DEPOSIT − Σ WITHDRAW   （期初資金也是一筆 INITIAL 的 DEPOSIT，不必特別處理）
     * 原生 SQL（nativeQuery = true），因為要寫 LEFT JOIN + CASE，用 SQL 比 JPQL 直觀。
     *   LEFT JOIN：沒有任何分錄的帳戶也要納入檢查。
     *   COALESCE(x, 0)：x 是 NULL（沒有分錄）時當作 0。
     */
    @Query(value = """
            SELECT a.id
            FROM account a
            LEFT JOIN ledger_entry e ON e.account_id = a.id
            WHERE a.user_id = :userId
            GROUP BY a.id, a.balance
            HAVING a.balance <> COALESCE(SUM(CASE e.direction WHEN 'DEPOSIT' THEN e.amount ELSE -e.amount END), 0)
            ORDER BY a.id
            """, nativeQuery = true)
    List<Long> findMismatchedAccountIds(@Param("userId") Long userId);

    /** 同上，但檢查「全系統所有帳戶」（含 SYSTEM）。系統層級的對帳用，不對使用者暴露帳戶 id。 */
    @Query(value = """
            SELECT a.id
            FROM account a
            LEFT JOIN ledger_entry e ON e.account_id = a.id
            GROUP BY a.id, a.balance
            HAVING a.balance <> COALESCE(SUM(CASE e.direction WHEN 'DEPOSIT' THEN e.amount ELSE -e.amount END), 0)
            ORDER BY a.id
            """, nativeQuery = true)
    List<Long> findAllMismatchedAccountIds();
}
