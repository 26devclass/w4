package com.example.wallet.transfer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO：轉帳結果。
 * replayed = true 代表「這是重複請求，我們沒有再轉一次，只是回傳上次的結果」。
 */
public record TransferResponse(
        String transferNo,
        TransferStatus status,
        Long fromAccountId,
        Long toAccountId,
        BigDecimal amount,
        LocalDateTime createdAt,
        boolean replayed
) {
    public static TransferResponse of(Transfer t, boolean replayed) {
        return new TransferResponse(t.getTransferNo(), t.getStatus(), t.getFromAccountId(),
                t.getToAccountId(), t.getAmount(), t.getCreatedAt(), replayed);
    }
}
