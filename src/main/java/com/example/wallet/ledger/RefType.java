package com.example.wallet.ledger;

import java.util.Set;

/**
 * 「這筆錢為什麼動」的來源代碼（ref_type）。這是全組共用的約定，新增來源要先和大家講。
 *
 * 為什麼用字串常數、不用 enum？
 * 資料庫欄位是 VARCHAR，組員的程式要傳字串進來；用常數可避免打錯字（RefType.STOCK_BUY），
 * 又不必讓每位組員的模組都依賴同一個 enum 的修改。真正的把關在 EntryRules（不在清單內的 refType 一律拒絕）。
 */
public final class RefType {

    private RefType() {
    }

    // ---- 組員功能：只能透過 AccountService.withdraw / deposit 使用 ----
    public static final String STOCK_BUY = "STOCK_BUY";               // 股票：買進（扣款）
    public static final String STOCK_SELL = "STOCK_SELL";             // 股票：賣出（入帳）
    public static final String MORTGAGE_PAYMENT = "MORTGAGE_PAYMENT"; // 房貸：繳款（扣款）
    public static final String HOUSE_SALE = "HOUSE_SALE";             // 房貸：賣房收益（入帳）

    // ---- 本模組自己使用，組員不能傳這兩個（withdraw / deposit 的白名單裡沒有它們）----
    public static final String TRANSFER = "TRANSFER"; // 帳戶之間轉帳
    public static final String INITIAL = "INITIAL";   // 期初資金（種子資料）

    /** withdraw（扣款）允許的來源。方向與來源對不上（例如用 STOCK_SELL 去扣款）會被擋下，避免對帳統計混亂。 */
    public static final Set<String> WITHDRAW_TYPES = Set.of(STOCK_BUY, MORTGAGE_PAYMENT);

    /** deposit（入帳）允許的來源。 */
    public static final Set<String> DEPOSIT_TYPES = Set.of(STOCK_SELL, HOUSE_SALE);
}
