package com.example.wallet.account;

import java.math.BigDecimal;

/** DTO：查餘額的回應。 */
public record BalanceResponse(Long accountId, BigDecimal balance, AccountStatus status) {

    public static BalanceResponse from(Account a) {
        return new BalanceResponse(a.getId(), a.getBalance(), a.getStatus());
    }
}
