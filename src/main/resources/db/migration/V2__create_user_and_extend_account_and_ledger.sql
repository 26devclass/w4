-- V2：使用者、帳戶擴充、轉帳主檔、分錄明細
-- 版本號分段約定：本檔屬於「帳戶/對帳」負責人（V1~V9）。股票用 V20~V29，房貸用 V30~V39，避免撞號。
-- 提醒：Flyway 套用過的檔案不能再改（會因 checksum 不符而啟動失敗）；要改就新增 V4、V5...
-- 假設：V1 建立的 account 表目前是空的，且 account.id 是 BIGINT AUTO_INCREMENT。

-- 1) app_user：登入用的使用者。password_hash 存的是 BCrypt 雜湊，絕不存明碼。
--    username 一律小寫存放，並加唯一約束（最後防線：兩人同時註冊同名，只有一個成功）。
CREATE TABLE app_user (
    id             BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username       VARCHAR(30)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,   -- BCrypt 輸出固定 60 字元，留 100 的餘裕
    created_at     DATETIME(6)  NOT NULL,
    CONSTRAINT uk_app_user_username UNIQUE (username)
);

-- 2) account 新增欄位
--    user_id      ：帳戶屬於哪位使用者（一個 user 可有多個帳戶；帳戶名稱 name 由使用者自己取）
--    status       ：ACTIVE（正常）/ FROZEN（凍結）
--    account_type ：USER（一般用戶）/ SYSTEM（系統帳戶，代表「系統以外的世界」）
--                   SYSTEM 是複式記帳的「對手方」：種子資金、買賣股票、繳房貸、賣房收益，
--                   錢都是從 SYSTEM 流出或流回 SYSTEM，所以全系統所有帳戶餘額加總恆為 0。
--    version      ：樂觀鎖版本號，每次 UPDATE 由 Hibernate 自動 +1
ALTER TABLE account
    ADD COLUMN user_id      BIGINT      NOT NULL,
    ADD COLUMN status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN account_type VARCHAR(20) NOT NULL DEFAULT 'USER',
    ADD COLUMN version      BIGINT      NOT NULL DEFAULT 0;

-- 3) 約束與索引（和上面分開寫，出錯時比較好定位）
--    chk_account_balance：一般帳戶餘額不得小於 0，由資料庫把關（MySQL 8.0.16 以上才會真的檢查 CHECK）。
--                         SYSTEM 帳戶的餘額是負數（代表「發出去的錢」），所以排除在外。
ALTER TABLE account
    ADD CONSTRAINT fk_account_user      FOREIGN KEY (user_id) REFERENCES app_user (id),
    ADD CONSTRAINT chk_account_balance  CHECK (account_type = 'SYSTEM' OR balance >= 0),
    ADD CONSTRAINT uk_account_user_name UNIQUE (user_id, name),   -- 同一位使用者的帳戶名稱不可重複
    ADD INDEX idx_account_user (user_id),
    ADD INDEX idx_account_type (account_type);

-- 4) transfer：一筆「資金移動」一列（交易主檔），固定對應兩列分錄（一列 WITHDRAW、一列 DEPOSIT）。
--    使用者轉帳、組員的 withdraw / deposit、期初資金，全都是一筆 transfer。
CREATE TABLE transfer (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transfer_no      VARCHAR(36)   NOT NULL,   -- 對外的交易序號（UUID），不讓外界看到自增 id
    idempotency_key  VARCHAR(64)   NOT NULL,   -- 使用者轉帳：前端傳來的冪等 Key；其他來源：等於 transfer_no
    from_account_id  BIGINT        NOT NULL,
    to_account_id    BIGINT        NOT NULL,
    amount           DECIMAL(15,2) NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    created_at       DATETIME(6)   NOT NULL,
    CONSTRAINT uk_transfer_no   UNIQUE (transfer_no),
    CONSTRAINT uk_transfer_idem UNIQUE (from_account_id, idempotency_key),
    CONSTRAINT fk_transfer_from FOREIGN KEY (from_account_id) REFERENCES account (id),
    CONSTRAINT fk_transfer_to   FOREIGN KEY (to_account_id)   REFERENCES account (id)
);

-- 5) ledger_entry：流水帳（分錄）。帳戶餘額的「每一次」變動都有一列，只新增、不修改、不刪除。
--    ref_type 說明「這筆錢為什麼動」：
--      INITIAL                                              期初資金（種子資料）
--      TRANSFER                                             使用者自己帳戶之間轉帳
--      STOCK_BUY / STOCK_SELL / MORTGAGE_PAYMENT / HOUSE_SALE   組員功能透過 AccountService 動帳
--    ref_id 的規則：
--      使用者那一側的分錄：組員傳進來的單據編號（轉帳則是交易序號）→ 靠它擋重複
--      SYSTEM 那一側的分錄：該筆 transfer 的交易序號（因為很多使用者的單號可能相同，不能共用）
CREATE TABLE ledger_entry (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transfer_id    BIGINT        NOT NULL,
    transfer_no    VARCHAR(36)   NOT NULL,   -- 刻意重複存一份，查明細時不用 JOIN
    account_id     BIGINT        NOT NULL,
    direction      VARCHAR(10)   NOT NULL,   -- WITHDRAW：餘額減少；DEPOSIT：餘額增加（本專案定義）
    amount         DECIMAL(15,2) NOT NULL,   -- 一律正數，方向看 direction
    balance_after  DECIMAL(15,2) NOT NULL,   -- 這筆分錄生效後的帳戶餘額（像存摺的結餘欄）
    ref_type       VARCHAR(30)   NOT NULL,
    ref_id         VARCHAR(64)   NOT NULL,
    created_at     DATETIME(6)   NOT NULL,
    CONSTRAINT fk_ledger_transfer FOREIGN KEY (transfer_id) REFERENCES transfer (id),
    CONSTRAINT fk_ledger_account  FOREIGN KEY (account_id)  REFERENCES account (id),
    CONSTRAINT chk_ledger_amount  CHECK (amount > 0),
    -- 冪等的最後防線：同一帳戶、同一張單、同一方向，只能有一列。
    -- 組員的程式重送，資料庫會擋下，不會重複扣款。
    CONSTRAINT uk_ledger_idem UNIQUE (account_id, ref_type, ref_id, direction),
    INDEX idx_ledger_account (account_id, id),
    INDEX idx_ledger_ref_type (ref_type)
);
