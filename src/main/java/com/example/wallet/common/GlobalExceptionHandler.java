package com.example.wallet.common;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * 全域例外處理：任何 Controller 丟出例外，都會被這裡接住，轉成統一的 JSON 錯誤格式。
 * @RestControllerAdvice = 「對所有 Controller 生效的建議」，回傳值直接寫成 JSON。
 * 這樣 Controller 與 Service 不必到處寫 try-catch。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 我們自己丟的業務例外（餘額不足、帳戶不存在…）
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
        ErrorCode code = ex.getErrorCode();
        return ResponseEntity.status(code.getHttpStatus())
                .body(ErrorResponse.of(code, ex.getMessage()));
    }

    // @Valid 驗證失敗（例如 amount 小於 0.01、name 空白）
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        // 把每個欄位的錯誤串成一句：「amount: 金額必須…; name: 不可空白」
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.getHttpStatus())
                .body(ErrorResponse.of(ErrorCode.VALIDATION_FAILED, message));
    }

    // JSON 格式壞掉（少括號、amount 傳了字串…）
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.getHttpStatus())
                .body(ErrorResponse.of(ErrorCode.VALIDATION_FAILED, "JSON 格式錯誤或欄位型別不符"));
    }

    // 樂觀鎖衝突：@Version 發現資料在我們讀取後被別人改過
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        return ResponseEntity.status(ErrorCode.CONCURRENT_UPDATE.getHttpStatus())
                .body(ErrorResponse.of(ErrorCode.CONCURRENT_UPDATE, ErrorCode.CONCURRENT_UPDATE.getDefaultMessage()));
    }

    // 資料庫唯一鍵 / 外鍵 / CHECK 約束被觸發。
    // 最常見的情況：兩個請求幾乎同時送出同一張單，應用程式層的冪等檢查沒攔到，
    // 資料庫的唯一鍵（uk_ledger_idem、uk_transfer_idem）當最後防線。此時交易已 rollback，錢沒有被重複動。
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex) {
        return ResponseEntity.status(ErrorCode.DATA_CONFLICT.getHttpStatus())
                .body(ErrorResponse.of(ErrorCode.DATA_CONFLICT, ErrorCode.DATA_CONFLICT.getDefaultMessage()));
    }
}
