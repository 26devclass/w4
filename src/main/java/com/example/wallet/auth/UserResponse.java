package com.example.wallet.auth;

/** DTO：回給前端的使用者資料。刻意不含 passwordHash。 */
public record UserResponse(Long id, String username) {
}
