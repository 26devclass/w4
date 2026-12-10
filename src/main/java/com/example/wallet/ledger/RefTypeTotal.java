package com.example.wallet.ledger;

import java.math.BigDecimal;

/**
 * 介面投影（Interface Projection）：原生 SQL 查詢結果的「形狀」。
 * Spring Data 會依「欄位別名 = getter 名稱」自動對應：SQL 的 AS refType → getRefType()。
 * 這個物件只在內部使用；回給前端前會轉成 record（Jackson 不太適合直接序列化投影代理物件）。
 */
public interface RefTypeTotal {
    String getRefType();
    BigDecimal getTotalDeposit();
    BigDecimal getTotalWithdraw();
}
