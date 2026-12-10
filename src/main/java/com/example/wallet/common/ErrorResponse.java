package com.example.wallet.common;

import java.time.LocalDateTime;

/**
 * 錯誤時回給前端的 JSON 格式。
 * record = Java 的「資料載體」語法：自動產生建構子、getter、equals、toString。
 * 回傳範例：{"code":"INSUFFICIENT_BALANCE","message":"餘額不足","timestamp":"2026-12-01T10:00:00"}
 */
public record ErrorResponse(String code, String message, LocalDateTime timestamp) {

    // 靜態工廠方法：用 ErrorResponse.of(...) 建立物件，少寫一點程式
    public static ErrorResponse of(ErrorCode errorCode, String message) {
        return new ErrorResponse(errorCode.name(), message, LocalDateTime.now());
    }
}
