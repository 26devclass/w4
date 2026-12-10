package com.example.wallet.account;

/**
 * 帳戶類型（這和「帳戶叫什麼名字」無關，名字仍由使用者自己取）：
 * USER   一般用戶帳戶，餘額不可為負。
 * SYSTEM 系統帳戶，代表「系統以外的世界」，是複式記帳的對手方：
 *          - 種子資金：SYSTEM → 使用者
 *          - 買股票、繳房貸（withdraw）：使用者 → SYSTEM
 *          - 賣股票、賣房收益（deposit）：SYSTEM → 使用者
 *        它的餘額通常是負數（代表「發出去的錢」），所以全系統餘額加總恆為 0，對帳才有基準。
 *        程式禁止使用者把 SYSTEM 當成轉帳的來源，否則任何人都能無限印鈔。
 */
public enum AccountType {
    USER,
    SYSTEM
}
