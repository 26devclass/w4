package com.example.wallet.ledger;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    /**
     * 衍生查詢（Derived Query）：Spring Data 會「從方法名稱」自動產生 SQL：
     *   findBy AccountId  → WHERE account_id = ?
     *   OrderBy Id Desc   → ORDER BY id DESC
     * 傳入 Pageable 就會加上 LIMIT，只撈需要的筆數。
     */
    List<LedgerEntry> findByAccountIdOrderByIdDesc(Long accountId, Pageable pageable);

    /**
     * 冪等檢查：這張單（帳戶 + 來源 + 單據編號 + 方向）是不是已經記過帳。
     * 欄位組合與資料庫唯一鍵 uk_ledger_idem 完全一致。
     */
    Optional<LedgerEntry> findByAccountIdAndRefTypeAndRefIdAndDirection(
            Long accountId, String refType, String refId, EntryDirection direction);

    /**
     * 依來源（ref_type）統計「某位使用者所有帳戶」的入帳與扣款總額（對帳用）。
     * 原生 SQL：JOIN account 才能依 user_id 過濾。
     *   CASE WHEN ... THEN e.amount ELSE 0 END：只加總符合方向的金額
     */
    @Query(value = """
            SELECT e.ref_type AS refType,
                   SUM(CASE WHEN e.direction = 'DEPOSIT' THEN e.amount ELSE 0 END) AS totalDeposit,
                   SUM(CASE WHEN e.direction = 'WITHDRAW'  THEN e.amount ELSE 0 END) AS totalWithdraw
            FROM ledger_entry e
            JOIN account a ON a.id = e.account_id
            WHERE a.user_id = :userId
            GROUP BY e.ref_type
            ORDER BY e.ref_type
            """, nativeQuery = true)
    List<RefTypeTotal> summarizeByRefType(@Param("userId") Long userId);

    /** 全系統某個方向（WITHDRAW 或 DEPOSIT）的金額總和，沒有資料時回傳 null（系統層級對帳用）。 */
    @Query("select sum(e.amount) from LedgerEntry e where e.direction = :direction")
    BigDecimal sumAmountByDirection(@Param("direction") EntryDirection direction);
}
