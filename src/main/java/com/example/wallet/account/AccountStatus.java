package com.example.wallet.account;

/** 帳戶狀態：ACTIVE 可正常收付；FROZEN 凍結後不能轉出、轉入，也不能被 withdraw / deposit。 */
public enum AccountStatus {
    ACTIVE,
    FROZEN
}
