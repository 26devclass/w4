package com.example.wallet.account;

import java.math.BigDecimal;

/**
 * 給組員看的帳戶摘要（listAccounts 的回傳型別）。
 * record：Java 16 起的語法，專門做「只裝資料的小物件」，建好之後欄位不能被修改。
 * 只放 id、名稱、餘額：不把 Entity 丟出去，組員拿不到 Account 也就改不到它的欄位。
 * 名稱是使用者自己取的自由文字，只用來顯示；組員的程式一律用 id 指定帳戶，不要用名稱找。
 */
public record AccountSummary(long id, String name, BigDecimal balance) {

    public static AccountSummary from(Account account) {
        return new AccountSummary(account.getId(), account.getName(), account.getBalance());
    }
}
