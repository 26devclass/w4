package com.example.wallet.auth;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class UserService {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** 註冊。帳號統一轉小寫，所以 Demo 與 demo 視為同一個帳號。 */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String username = normalize(request.username());

        // 先檢查，能給使用者友善的錯誤訊息
        if (appUserRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.USERNAME_TAKEN);
        }
        try {
            // encode()：把明碼變成 BCrypt 雜湊。BCrypt 每次會隨機加「鹽（salt）」，
            // 所以同樣的密碼每次算出來都不同，但驗證時仍然能比對成功。
            // saveAndFlush：立刻送出 INSERT，這樣唯一鍵衝突會在這裡就丟出，我們才接得到。
            AppUser saved = appUserRepository.saveAndFlush(
                    new AppUser(username, passwordEncoder.encode(request.password())));
            return new UserResponse(saved.getId(), saved.getUsername());
        } catch (DataIntegrityViolationException e) {
            // 兩個人同時註冊同名：都通過上面的檢查，但資料庫的唯一鍵只讓一個成功
            throw new BusinessException(ErrorCode.USERNAME_TAKEN);
        }
    }

    /** 登入時也要用同樣的規則整理帳號。 */
    public static String normalize(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
