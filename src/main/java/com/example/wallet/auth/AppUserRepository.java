package com.example.wallet.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    /** 衍生查詢：WHERE username = ? */
    Optional<AppUser> findByUsername(String username);

    /** 衍生查詢：SELECT COUNT(*) > 0 WHERE username = ?，註冊時先檢查是否重名。 */
    boolean existsByUsername(String username);
}
