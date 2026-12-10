package com.example.wallet.ledger;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;

import java.math.BigDecimal;

/**
 * withdraw / deposit 的輸入檢查。
 * 獨立成一個類別，是因為「真正的實作」與「給組員測試用的假實作」要用同一套規則，
 * 否則假實作會放行真實作會拒絕的資料，組員到整合時才發現就太晚了。
 */
public final class EntryRules {

    private EntryRules() {
    }

    public static void validate(BigDecimal amount, String refType, String refId, EntryDirection direction) {
        // ① 金額：必須 > 0。方向由 withdraw / deposit 決定，所以金額永遠是正數
        if (amount == null || amount.signum() <= 0) { // signum()：正數回 1、零回 0、負數回 -1
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "金額必須大於 0");
        }
        // ② 最多 2 位小數（資料庫是 DECIMAL(15,2)，多的位數會被默默四捨五入，帳就不準了）
        if (amount.scale() > 2) { // scale()：小數位數
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "金額最多 2 位小數");
        }
        // ③ 整數部分最多 13 位（DECIMAL(15,2) = 13 位整數 + 2 位小數）
        if (amount.precision() - amount.scale() > 13) { // precision()：總位數
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "金額過大");
        }
        // ④ refType 不可空，且必須是這個方向允許的來源
        if (refType == null || refType.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "refType 不可空白");
        }
        boolean allowed = (direction == EntryDirection.WITHDRAW)
                ? RefType.WITHDRAW_TYPES.contains(refType)
                : RefType.DEPOSIT_TYPES.contains(refType);
        if (!allowed) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "refType 不適用於此操作（" + direction + "）：" + refType);
        }
        // ⑤ refId 不可空（它是冪等的依據，也是對帳時追到「哪一張單」的線索）
        if (refId == null || refId.isBlank() || refId.length() > 64) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "refId 不可空白，且最長 64 字");
        }
    }
}
