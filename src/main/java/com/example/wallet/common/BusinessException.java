package com.example.wallet.common;

/**
 * 業務例外：程式判斷「這件事不能做」時丟出。
 *
 * 為什麼繼承 RuntimeException？
 * Spring 的 @Transactional「預設只在遇到 RuntimeException（非受檢例外）時 rollback」。
 * 如果繼承 Exception，丟出後交易反而會 commit，造成「錢扣了、後面卻失敗」的嚴重 bug。
 *
 * 對組員也有意義：他們呼叫 withdraw 時若丟出此例外，而他們的方法有 @Transactional，
 * 例外往外傳 → 他們建立的買單也會一起 rollback。
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    /** 使用錯誤碼的預設訊息。 */
    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getDefaultMessage()); // 呼叫父類別，設定 getMessage() 的內容
        this.errorCode = errorCode;
    }

    /** 同一個錯誤碼，但想講得更具體（例如「金額最多兩位小數」）時用這個。 */
    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
