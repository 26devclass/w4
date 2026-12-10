package com.example.wallet.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entity（實體）：一個 Java 物件對應資料庫 account 表的一列。
 * 一位使用者（AppUser）可以有多個帳戶（活存、證券交割戶、房貸扣款戶……），帳戶名稱由使用者自己取。
 * 另有一個 SYSTEM 類型的帳戶（見 AccountType），是記帳的對手方，不屬於任何一般使用者。
 */
@Entity                  // 告訴 JPA：這個類別要對應到資料表
@Table(name = "account") // 對應的表名
public class Account {

    @Id // 這個欄位是主鍵
    @GeneratedValue(strategy = GenerationType.IDENTITY) // 主鍵由 MySQL 的 AUTO_INCREMENT 產生
    private Long id;

    // 這個帳戶屬於哪位使用者。用 Long 存 id（不用 @ManyToOne）：簡單、沒有延遲載入的坑。
    // updatable = false：帳戶一旦開立，擁有者不能被改（防止「把別人的帳戶改成我的」）
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false, length = 50)
    private String name;

    // BigDecimal：處理金額的正確型別。double 會有 0.1+0.2=0.30000000000000004 的誤差，金錢絕不能用。
    @Column(nullable = false, precision = 15, scale = 2) // 對應 DECIMAL(15,2)
    private BigDecimal balance;

    // EnumType.STRING：資料庫存 "ACTIVE" 這種文字（不要用 ORDINAL，存 0/1，之後調整順序會全錯）
    // @JdbcTypeCode(VARCHAR)：Hibernate 在 MySQL 上預設會期待 enum 欄位，
    //   但我們的欄位是 VARCHAR，不加這行 ddl-auto=validate 會報「型別不符」。
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    // 帳戶類型：USER / SYSTEM。updatable = false：開立後不能改（不能把一般帳戶改成 SYSTEM 來印鈔）
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_type", nullable = false, updatable = false, length = 20) // 欄位名與屬性名不同，用 name 指定
    private AccountType type;

    // 樂觀鎖版本號：每次 UPDATE，Hibernate 會把 SQL 寫成
    //   UPDATE ... SET ..., version = version + 1 WHERE id = ? AND version = ?
    // 如果別人先改過（version 已變），更新筆數為 0，Hibernate 丟出 OptimisticLockingFailure。
    // 我們主要靠悲觀鎖防搶，這個是「第二層保險」。
    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false) // updatable=false：建立後不可改
    private LocalDateTime createdAt;

    // JPA 規定 Entity 必須有「無參數建構子」（給 Hibernate 用）。
    // protected：不讓一般程式碼直接 new Account()，強迫大家用下面的 open()。
    protected Account() {
    }

    /** 靜態工廠方法：替某位使用者開一個新帳戶。餘額固定從 0 開始，使用者無法指定。 */
    public static Account open(Long userId, String name) {
        Account account = new Account();
        account.userId = userId;
        account.name = name;
        account.balance = BigDecimal.ZERO;
        account.status = AccountStatus.ACTIVE;
        account.type = AccountType.USER; // 使用者只能開 USER 帳戶；SYSTEM 只存在於種子資料
        account.createdAt = LocalDateTime.now();
        return account;
    }

    // ===== 業務方法：把「怎麼改餘額」放在 Entity 自己身上，外部不能亂 setBalance =====
    // 這兩個方法是 public，但只有「記流水帳的地方」（AccountServiceImpl、TransferService）會呼叫它們。
    // 組員的程式不該、也不需要碰 Account Entity：他們只用 AccountService 介面。

    /** 扣款。BigDecimal 不能用 - 號，要用 subtract()，而且回傳「新物件」，要重新指定回去。 */
    public void withdraw(BigDecimal amount) {
        this.balance = this.balance.subtract(amount);
    }

    /** 入帳。 */
    public void deposit(BigDecimal amount) {
        this.balance = this.balance.add(amount);
    }

    public boolean isSystem() {
        return this.type == AccountType.SYSTEM;
    }

    public boolean isFrozen() {
        return this.status == AccountStatus.FROZEN;
    }

    // ===== getter：讓外部「讀」欄位（故意不提供 setter，避免被隨便改） =====
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public BigDecimal getBalance() { return balance; }
    public AccountStatus getStatus() { return status; }
    public AccountType getType() { return type; }
    public Long getVersion() { return version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
