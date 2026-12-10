package com.example.wallet.account;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** DTO：回給前端的帳戶資料。不直接回傳 Entity，避免洩漏內部欄位（如 version）。 */
public record AccountResponse(
        Long id,
        String name,
        BigDecimal balance,
        AccountStatus status,
        LocalDateTime createdAt
) {
    // Entity → DTO 的轉換
    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getName(), a.getBalance(), a.getStatus(), a.getCreatedAt());
    }
}
