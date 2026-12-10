package com.example.wallet.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO（Data Transfer Object）：前端「傳進來」的資料格式。
 * 注意：這裡完全沒有 balance 欄位，所以前端想傳 balance 也會被忽略。
 * 驗證註解：Controller 加了 @Valid 後，Spring 會自動檢查。
 */
public record CreateAccountRequest(
        @NotBlank(message = "帳戶名稱不可空白")           // 不可 null、空字串、全空白
        @Size(max = 50, message = "帳戶名稱最長 50 字")
        String name
) {
}
