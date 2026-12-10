package com.example.wallet.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import java.nio.charset.StandardCharsets;

/**
 * 安全設定：誰可以進哪些網址。
 * 做法：Session 登入。登入成功後伺服器記住「這個 Session 是誰」，瀏覽器之後每個請求自動帶 Cookie（JSESSIONID）。
 */
@Configuration
public class SecurityConfig {

    /** 密碼編碼器。BCrypt 是專門為密碼設計的「刻意很慢」的雜湊演算法，讓暴力破解變得很貴。 */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** 驗證帳密的元件。Spring 會自動把上面的 PasswordEncoder 與 AppUserDetailsService 接起來。 */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    /** 負責把「登入狀態」存進 / 讀出 HTTP Session。AuthController 登入成功後要手動存。 */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF（跨站請求偽造）防護：此處為了學習階段簡化而關閉，改靠 SameSite Cookie（見導讀）。
                // 這是「已知的取捨」，面試時要能誠實說明；上線前應啟用 CSRF Token。
                .csrf(AbstractHttpConfigurer::disable)
                // 我們自己寫登入 API，所以關掉 Spring 內建的登入頁、Basic 認證與登出
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        // 這兩個網址不用登入（否則沒人能登入）
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        // 其餘全部要登入。預設拒絕（deny by default）比「逐一列出要保護的」安全：新增的網址自動受保護
                        .anyRequest().authenticated())
                // 沒登入就存取受保護網址時，回我們統一格式的 401 JSON（預設會回空內容或導向登入頁）
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(401);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.getWriter().write("{\"code\":\"UNAUTHENTICATED\",\"message\":\"請先登入\"}");
                }));
        return http.build();
    }
}
