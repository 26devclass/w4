package com.example.wallet.reconciliation;

import com.example.wallet.ledger.RefTypeTotal;

import java.math.BigDecimal;

/**
 * 對帳報表的一列：某個來源功能（ref_type）總共入帳多少、扣款多少、淨變動多少。
 * 例如 STOCK_BUY 扣了 30000、STOCK_SELL 入了 32000 → 股票功能整體賺 2000（淨變動以「入帳 − 扣款」計）。
 */
public record RefTypeSummary(String refType, BigDecimal totalDeposit, BigDecimal totalWithdraw, BigDecimal net) {

    public static RefTypeSummary from(RefTypeTotal t) {
        return new RefTypeSummary(t.getRefType(), t.getTotalDeposit(), t.getTotalWithdraw(),
                t.getTotalDeposit().subtract(t.getTotalWithdraw()));
    }
}
