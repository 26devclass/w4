-- V3：示範用種子資料（僅開發用）
-- 設計：每一分錢都要有來源。所以用一個 SYSTEM 帳戶「轉」錢給各使用者帳戶，
--       而且同樣寫入 transfer 與 ledger_entry（ref_type = 'INITIAL'）。這樣對帳時：
--         (1) 全部 WITHDRAW 總和 = 全部 DEPOSIT 總和
--         (2) 每個帳戶 balance = 該帳戶 DEPOSIT 總和 - WITHDRAW 總和（期初也在流水帳裡，不必特別扣）
--         (3) 所有帳戶（含 SYSTEM 的負數）餘額加總 = 0
-- 使用者：
--   1 system：系統帳戶的擁有者，不能登入（密碼欄位不是合法的 BCrypt 雜湊，永遠比對失敗）
--   2 demo、3 guest：密碼都是 demo1234（BCrypt 雜湊）。只供開發示範，正式環境絕不可用。
-- 假設：account 表目前是空的（id 1~5 還沒被用）。

INSERT INTO app_user (id, username, password_hash, created_at) VALUES
    (1, 'system', '!no-login', NOW(6)),
    (2, 'demo',   '$2b$10$LCaFDmXjF1qTxujaxSfmSef6uYIfM/dT4Wti/beK1gt66yP8IuTLe', NOW(6)),
    (3, 'guest',  '$2b$10$LCaFDmXjF1qTxujaxSfmSef6uYIfM/dT4Wti/beK1gt66yP8IuTLe', NOW(6));

-- SYSTEM 的餘額 = 發出去的總額取負：-(50000 + 100000 + 20000 + 1000) = -171000
INSERT INTO account (id, user_id, name, balance, status, account_type, version, created_at) VALUES
    (1, 1, 'SYSTEM',       -171000.00, 'ACTIVE', 'SYSTEM', 0, NOW(6)),
    (2, 2, '活存帳戶',       50000.00, 'ACTIVE', 'USER',   0, NOW(6)),
    (3, 2, '證券交割戶',    100000.00, 'ACTIVE', 'USER',   0, NOW(6)),
    (4, 2, '房貸扣款戶',     20000.00, 'ACTIVE', 'USER',   0, NOW(6)),
    (5, 3, '訪客活存',        1000.00, 'ACTIVE', 'USER',   0, NOW(6));

INSERT INTO transfer (id, transfer_no, idempotency_key, from_account_id, to_account_id, amount, status, created_at) VALUES
    (1, 'seed-0001', 'seed-0001', 1, 2,  50000.00, 'SUCCESS', NOW(6)),
    (2, 'seed-0002', 'seed-0002', 1, 3, 100000.00, 'SUCCESS', NOW(6)),
    (3, 'seed-0003', 'seed-0003', 1, 4,  20000.00, 'SUCCESS', NOW(6)),
    (4, 'seed-0004', 'seed-0004', 1, 5,   1000.00, 'SUCCESS', NOW(6));

-- 每筆 transfer 兩列分錄。使用者側 ref_id = seed-000n；SYSTEM 側 ref_id = seed-000n-sys（唯一鍵不可重複）
INSERT INTO ledger_entry (transfer_id, transfer_no, account_id, direction, amount, balance_after, ref_type, ref_id, created_at) VALUES
    (1, 'seed-0001', 1, 'WITHDRAW',   50000.00,  -50000.00, 'INITIAL', 'seed-0001-sys', NOW(6)),
    (1, 'seed-0001', 2, 'DEPOSIT',  50000.00,   50000.00, 'INITIAL', 'seed-0001',     NOW(6)),
    (2, 'seed-0002', 1, 'WITHDRAW',  100000.00, -150000.00, 'INITIAL', 'seed-0002-sys', NOW(6)),
    (2, 'seed-0002', 3, 'DEPOSIT', 100000.00,  100000.00, 'INITIAL', 'seed-0002',     NOW(6)),
    (3, 'seed-0003', 1, 'WITHDRAW',   20000.00, -170000.00, 'INITIAL', 'seed-0003-sys', NOW(6)),
    (3, 'seed-0003', 4, 'DEPOSIT',  20000.00,   20000.00, 'INITIAL', 'seed-0003',     NOW(6)),
    (4, 'seed-0004', 1, 'WITHDRAW',    1000.00, -171000.00, 'INITIAL', 'seed-0004-sys', NOW(6)),
    (4, 'seed-0004', 5, 'DEPOSIT',   1000.00,    1000.00, 'INITIAL', 'seed-0004',     NOW(6));
