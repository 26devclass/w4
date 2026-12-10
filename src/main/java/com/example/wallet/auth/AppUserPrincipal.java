package com.example.wallet.auth;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Principal（當事人）：登入成功後，Spring Security 放進 Session 的「目前使用者是誰」。
 * 實作 UserDetails 是 Spring Security 規定的格式。
 * 我們多放一個 id，這樣之後任何地方都能知道「目前登入者的 user id」，用來判斷帳戶是不是他的。
 */
public class AppUserPrincipal implements UserDetails {

    private final Long id;
    private final String username;
    private final String passwordHash;

    public AppUserPrincipal(AppUser user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.passwordHash = user.getPasswordHash();
    }

    public Long getId() { return id; }

    @Override public String getUsername() { return username; }
    @Override public String getPassword() { return passwordHash; } // Spring 用它和輸入的密碼比對

    // 權限：本專案只有「一般使用者」一種角色
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    // 帳號是否過期 / 鎖定 / 密碼過期 / 啟用：本專案不做這些功能，一律 true
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return true; }
}
