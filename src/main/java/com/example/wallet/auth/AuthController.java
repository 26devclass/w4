package com.example.wallet.auth;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(UserService userService,
                          AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository) {
        this.userService = userService;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
    }

    /** POST /api/auth/register：註冊（不會自動登入，要再呼叫 login）。 */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }

    /** POST /api/auth/login：登入。成功後回應會帶 Set-Cookie: JSESSIONID，之後請求自動帶上。 */
    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest request,
                              HttpServletRequest httpRequest,
                              HttpServletResponse httpResponse) {
        Authentication authentication;
        try {
            // 交給 AuthenticationManager：它會呼叫 AppUserDetailsService 找人，再用 BCrypt 比對密碼
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            UserService.normalize(request.username()), request.password()));
        } catch (AuthenticationException e) {
            // 帳號不存在、密碼錯誤都走這裡，統一回同一個訊息
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        // 防「Session 固定攻擊」：若登入前就有 Session，登入成功時換一個新的 Session id
        if (httpRequest.getSession(false) != null) {
            httpRequest.changeSessionId();
        }

        // 把登入狀態存進 Session（Spring Security 6 起要自己明確存，不會自動存）
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        AppUserPrincipal principal = (AppUserPrincipal) authentication.getPrincipal();
        return new UserResponse(principal.getId(), principal.getUsername());
    }

    /** POST /api/auth/logout：登出，作廢 Session。 */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false); // false：沒有就不要新建
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    /** GET /api/auth/me：目前登入的是誰（前端用來判斷是否已登入）。 */
    @GetMapping("/me")
    public UserResponse me() {
        Long userId = CurrentUser.id();
        // 直接由 Session 內的 principal 組出回應，不用再查資料庫
        AppUserPrincipal principal = (AppUserPrincipal) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
        return new UserResponse(userId, principal.getUsername());
    }
}
