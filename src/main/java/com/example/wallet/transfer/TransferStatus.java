package com.example.wallet.transfer;

/**
 * 轉帳狀態。目前轉帳在同一個資料庫交易內完成：成功就 commit，失敗就整筆 rollback（不會留下紀錄），
 * 所以資料庫裡只會出現 SUCCESS。保留 enum 是為了之後擴充（例如 PENDING、REVERSED 沖正）。
 */
public enum TransferStatus {
    SUCCESS
}
