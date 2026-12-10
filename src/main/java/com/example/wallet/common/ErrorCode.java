package com.example.wallet.common;

import org.springframework.http.HttpStatus;

/**
 * 錯誤碼清單（enum = 列舉，一組固定的常數）。
 * 好處：全專案的錯誤只有這幾種，前端可以依 code 判斷，不必解析文字。
 * 每個常數帶兩個值：HTTP 狀態碼、預設訊息。
 */
public enum ErrorCode {

    // 400：請求本身有問題（格式、欄位）
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "請求格式或欄位不正確"),
    SAME_ACCOUNT(HttpStatus.BAD_REQUEST, "轉出與轉入帳戶不可相同"),

    // 401：沒登入，或帳密不對
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "請先登入"),
    // 帳號不存在與密碼錯誤「故意回同一個訊息」，避免讓攻擊者用來探測哪些帳號存在
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "帳號或密碼錯誤"),

    // 404：找不到資源。
    // 「帳戶屬於別人」也回這個：對外表現成「不存在」，不洩漏「這個 id 真的有帳戶」。
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "帳戶不存在"),

    // 422：請求格式沒問題，但違反業務規則
    INSUFFICIENT_BALANCE(HttpStatus.UNPROCESSABLE_ENTITY, "餘額不足"),
    ACCOUNT_FROZEN(HttpStatus.UNPROCESSABLE_ENTITY, "帳戶已凍結"),
    TRANSFER_NOT_ALLOWED(HttpStatus.UNPROCESSABLE_ENTITY, "此帳戶不可作為轉出帳戶"),

    // 409：與目前狀態衝突
    USERNAME_TAKEN(HttpStatus.CONFLICT, "此帳號已被使用"),
    ACCOUNT_NAME_TAKEN(HttpStatus.CONFLICT, "你已經有同名的帳戶"),
    IDEMPOTENCY_KEY_CONFLICT(HttpStatus.CONFLICT, "此冪等 Key（或單據編號）已被用在內容不同的請求"),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "資料同時被修改，請稍後重試"),
    DATA_CONFLICT(HttpStatus.CONFLICT, "資料衝突（可能是重複請求），請重試");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    // enum 的建構子：上面每個常數括號裡的值會傳到這裡
    ErrorCode(HttpStatus httpStatus, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
