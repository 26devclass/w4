package com.example.wallet.auth;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 取得「目前登入者」的小工具。
 *
 * SecurityContextHolder 預設把登入資訊放在「目前執行緒（ThreadLocal）」。
 * 一個 HTTP 請求從頭到尾由同一個執行緒處理，所以 Controller、Service 都能取到同一個人。
 * 注意：如果你自己開新執行緒（例如測試的執行緒池），新執行緒裡是「沒登入」的，要自己設定。
 */
public final class CurrentUser {

    private CurrentUser() { // 工具類別不讓人 new
    }

    /** 目前登入者的 user id；沒登入就丟 UNAUTHENTICATED（401）。 */
    public static Long id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        // 沒登入時，Spring 會放一個匿名身分，它的 principal 是字串 "anonymousUser"，不是 AppUserPrincipal
        if (auth == null || !(auth.getPrincipal() instanceof AppUserPrincipal principal)) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        return principal.getId();
    }
}
