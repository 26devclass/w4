package com.example.wallet.reconciliation;

import java.math.BigDecimal;
import java.util.List;

/**
 * 對帳結果。balanced = true 代表以下兩層檢查全部通過：
 *
 * 【你自己的帳戶】（只涵蓋目前登入者）
 *  1. 沒有任何帳戶的 balance ≠ 該帳戶流水帳累計（Σ入帳 − Σ扣款）→ mismatchedAccountIds 為空
 *
 * 【全系統】（涵蓋所有使用者與 SYSTEM 帳戶；只回傳是否通過，不揭露別人的金額與帳戶）
 *  2. 所有帳戶（含 SYSTEM 的負數）餘額加總 = 0：錢沒有憑空增減
 *  3. 全部 WITHDRAW 總額 = 全部 DEPOSIT 總額：借貸平衡
 *  4. 沒有任何帳戶（含 SYSTEM）的 balance ≠ 流水帳累計
 *
 * byRefType 是你自己帳戶的明細：每個功能（期初、轉帳、買股票、繳房貸…）各入帳、扣款多少，
 * 出問題時用來縮小範圍。
 */
public record ReconciliationResponse(
        boolean balanced,
        BigDecimal totalBalance,
        List<Long> mismatchedAccountIds,
        boolean systemBalanced,
        List<RefTypeSummary> byRefType
) {
}
