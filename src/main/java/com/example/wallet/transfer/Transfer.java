package com.example.wallet.transfer;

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
import java.util.UUID;

/**
 * 資金移動主檔：一筆一列，固定對應兩列分錄（ledger_entry）。
 * 使用者轉帳、組員的 withdraw / deposit（使用者 ⇄ SYSTEM）、期初資金，都是一筆 Transfer。
 */
@Entity
@Table(name = "transfer")
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 對外公開的交易序號。不直接把自增 id 給外界（會洩漏交易量，也容易被猜）。
    @Column(name = "transfer_no", nullable = false, updatable = false, length = 36)
    private String transferNo;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "from_account_id", nullable = false, updatable = false)
    private Long fromAccountId;

    @Column(name = "to_account_id", nullable = false, updatable = false)
    private Long toAccountId;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Transfer() { // 給 JPA 用
    }

    public Transfer(String idempotencyKey, Long fromAccountId, Long toAccountId, BigDecimal amount) {
        this.transferNo = UUID.randomUUID().toString(); // 隨機產生 36 字元的唯一序號
        this.idempotencyKey = idempotencyKey;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
        this.status = TransferStatus.SUCCESS;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 由 AccountService（withdraw / deposit）建立的資金移動：沒有前端傳來的冪等 Key，
     * 重複請求的防護在流水帳的唯一鍵（uk_ledger_idem），所以 key 直接用交易序號，保證不重複。
     */
    public static Transfer forLedger(Long fromAccountId, Long toAccountId, BigDecimal amount) {
        Transfer t = new Transfer("x", fromAccountId, toAccountId, amount); // 先用占位 key，下一行改成 transferNo
        t.idempotencyKey = t.transferNo;
        return t;
    }

    public Long getId() { return id; }
    public String getTransferNo() { return transferNo; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Long getFromAccountId() { return fromAccountId; }
    public Long getToAccountId() { return toAccountId; }
    public BigDecimal getAmount() { return amount; }
    public TransferStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
