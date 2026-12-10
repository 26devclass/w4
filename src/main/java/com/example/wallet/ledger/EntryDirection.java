package com.example.wallet.ledger;

/**
 * 分錄方向：只描述「這個帳戶的錢往哪個方向走」，不使用會計的借方 / 貸方
 * （借貸會因為站的角度不同而意思相反，容易看反）。
 *   WITHDRAW：這個帳戶的餘額「減少」（錢從這個帳戶出去）
 *   DEPOSIT ：這個帳戶的餘額「增加」（錢進到這個帳戶）
 * 為什麼動錢，由 ref_type 說明（轉帳、買股票、繳房貸…），兩者分工：方向說「往哪走」，ref_type 說「為什麼」。
 * 一筆資金移動固定兩列分錄：轉出方 WITHDRAW、轉入方 DEPOSIT，金額相同。
 */
public enum EntryDirection {
    WITHDRAW,
    DEPOSIT
}
