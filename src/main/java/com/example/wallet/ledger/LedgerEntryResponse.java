package com.example.wallet.ledger;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** DTO：交易明細的一列，像存摺的一行。 */
public record LedgerEntryResponse(
        Long entryId,
        String refType,       // 來源功能：TRANSFER、STOCK_BUY...
        String refId,         // 來源單據編號
        String transferNo,    // 這筆資金移動的交易序號
        EntryDirection direction,
        BigDecimal amount,
        BigDecimal balanceAfter,
        LocalDateTime createdAt
) {
    public static LedgerEntryResponse from(LedgerEntry e) {
        return new LedgerEntryResponse(e.getId(), e.getRefType(), e.getRefId(), e.getTransferNo(),
                e.getDirection(), e.getAmount(), e.getBalanceAfter(), e.getCreatedAt());
    }
}
