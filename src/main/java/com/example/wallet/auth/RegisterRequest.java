package com.example.wallet.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** DTO：註冊請求。 */
public record RegisterRequest(
        @NotBlank(message = "帳號不可空白")
        @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$", message = "帳號為 3~30 個英數字或底線")
        String username,

        // BCrypt 只看前 72 bytes，所以上限設 72。建議使用英數字（中文一字佔多個 byte）。
        @NotBlank(message = "密碼不可空白")
        @Size(min = 8, max = 72, message = "密碼長度需為 8~72 字")
        String password
) {
}
