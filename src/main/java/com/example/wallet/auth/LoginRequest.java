package com.example.wallet.auth;

import jakarta.validation.constraints.NotBlank;

/** DTO：登入請求。 */
public record LoginRequest(
        @NotBlank(message = "帳號不可空白") String username,
        @NotBlank(message = "密碼不可空白") String password
) {
}
