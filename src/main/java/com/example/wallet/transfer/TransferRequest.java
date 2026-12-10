package com.example.wallet.transfer;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * DTO：轉帳請求。
 * 範例 JSON：
 * {"fromAccountId":2,"toAccountId":3,"amount":100.00,"idempotencyKey":"7f3c-abc"}
 *
 * idempotencyKey 由前端產生（例如每次按「確認轉帳」時產生一個 UUID）。
 * 網路逾時而重送時，前端必須帶「同一個」key，後端才認得出是重複請求。
 * （業界也常放在 HTTP Header：Idempotency-Key，這裡放 body 比較好驗證。）
 */
public record TransferRequest(
        @NotNull(message = "轉出帳戶不可為空") Long fromAccountId,
        @NotNull(message = "轉入帳戶不可為空") Long toAccountId,

        @NotNull(message = "金額不可為空")
        @DecimalMin(value = "0.01", message = "金額至少 0.01")        // 擋掉 0 與負數
        @Digits(integer = 13, fraction = 2, message = "金額最多 13 位整數、2 位小數") // 擋掉 10.001
        BigDecimal amount,

        @NotBlank(message = "idempotencyKey 不可空白")
        @Size(max = 64, message = "idempotencyKey 最長 64 字")
        String idempotencyKey
) {
}
