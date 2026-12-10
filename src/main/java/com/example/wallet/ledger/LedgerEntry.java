package com.example.wallet.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 流水帳（分錄）：帳戶餘額每一次變動的紀錄。
 * 每筆資金移動（Transfer）固定產生兩列：一列 WITHDRAW（餘額減少）、一列 DEPOSIT（餘額增加），金額相同。
 * 分錄只會新增，永遠不修改、不刪除（帳務的基本原則：要更正就再新增一筆沖正）。
 * 所以這個 Entity 沒有 setter，也沒有修改用的方法。
 */
@Entity
@Table(name = "ledger_entry")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 用 Long 存 id，而不是 @ManyToOne 關聯物件：簡單、沒有延遲載入（lazy loading）的坑，也不會不小心多撈資料。
    @Column(name = "transfer_id", nullable = false, updatable = false)
    private Long transferId;

    @Column(name = "transfer_no", nullable = false, updatable = false, length = 36)
    private String transferNo;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, updatable = false, length = 10)
    private EntryDirection direction;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal balanceAfter;

    // 這筆錢為什麼動（來源功能），見 RefType
    @Column(name = "ref_type", nullable = false, updatable = false, length = 30)
    private String refType;

    // 來源單據編號。使用者那一側 = 組員傳入的單號（轉帳則是交易序號）；SYSTEM 那一側 = 交易序號
    @Column(name = "ref_id", nullable = false, updatable = false, length = 64)
    private String refId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected LedgerEntry() { // 給 JPA 用
    }

    public LedgerEntry(Long transferId, String transferNo, Long accountId, EntryDirection direction,
                       BigDecimal amount, BigDecimal balanceAfter, String refType, String refId) {
        this.transferId = transferId;
        this.transferNo = transferNo;
        this.accountId = accountId;
        this.direction = direction;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.refType = refType;
        this.refId = refId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTransferId() { return transferId; }
    public String getTransferNo() { return transferNo; }
    public Long getAccountId() { return accountId; }
    public EntryDirection getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public String getRefType() { return refType; }
    public String getRefId() { return refId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
