package com.example.wallet.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 使用者（登入帳號）。對應 app_user 表。
 * 注意名稱：不叫 User，因為 user 在很多資料庫是保留字；也避免和 Spring Security 的 User 類別混淆。
 * 它「不是」銀行帳戶（Account）：一個 AppUser 可以擁有多個 Account。
 */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 30)
    private String username;

    // 存 BCrypt 雜湊，不是密碼本身。雜湊是單向的：能驗證「這個密碼對不對」，但無法還原出密碼。
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AppUser() { // 給 JPA 用
    }

    public AppUser(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
