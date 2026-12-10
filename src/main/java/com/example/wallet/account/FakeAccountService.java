package com.example.wallet.account;

import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import com.example.wallet.ledger.EntryDirection;
import com.example.wallet.ledger.EntryRules;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 給組員開發、測試用的「假」AccountService：資料全放記憶體，不連資料庫。
 * 目的：真正的版本還沒完成或不想依賴資料庫時，組員也能測自己的買賣股票、房貸邏輯。
 *
 * 兩種用法：
 *  1. 單元測試：直接 new FakeAccountService()，不需要 Spring，也不需要登入。
 *  2. 整個網站：啟動參數加 --spring.profiles.active=fake-account（此時真實作不會被建立）。
 *
 * 行為與真實作一致：同一套輸入檢查（EntryRules）、餘額不足、重複送單冪等、同單不同金額衝突、
 * 帳戶不屬於這個 userId 一律 ACCOUNT_NOT_FOUND。
 * 不一致的地方：不寫流水帳、沒有 SYSTEM 對手分錄、不支援凍結。
 *
 * 內建資料（帳戶 id 與真實的種子資料 V3 相同，換成真實作時測試不用改）：
 *   使用者 2（demo） ：帳戶 2 活存帳戶 50000、3 證券交割戶 100000、4 房貸扣款戶 20000
 *   使用者 3（guest）：帳戶 5 訪客活存 1000
 * 想測「用別人的帳戶會失敗」：userId = 2 去動帳戶 5，會得到 ACCOUNT_NOT_FOUND。
 *
 * synchronized：同一時間只讓一個執行緒進入方法，避免多執行緒同時改 Map 造成錯亂（假實作用最簡單的做法）。
 */
@Service
@Profile("fake-account")
public class FakeAccountService implements AccountService {

    private final Map<Long, Long> owners = new HashMap<>();          // 帳戶 id → 擁有者 userId
    private final Map<Long, String> names = new HashMap<>();
    private final Map<Long, BigDecimal> balances = new HashMap<>();
    // 記錄「已處理過的單」：key = 帳戶|來源|單號|方向，value = 當時的金額
    private final Map<String, BigDecimal> applied = new HashMap<>();

    public FakeAccountService() {
        reset();
    }

    /** 還原成初始狀態（測試與測試之間呼叫）。 */
    public synchronized void reset() {
        owners.clear();
        names.clear();
        balances.clear();
        applied.clear();
        add(2L, 2L, "活存帳戶", "50000.00");
        add(3L, 2L, "證券交割戶", "100000.00");
        add(4L, 2L, "房貸扣款戶", "20000.00");
        add(5L, 3L, "訪客活存", "1000.00");
    }

    private void add(Long accountId, Long userId, String name, String balance) {
        owners.put(accountId, userId);
        names.put(accountId, name);
        balances.put(accountId, new BigDecimal(balance));
    }

    @Override
    public synchronized void withdraw(long userId, long accountId, BigDecimal amount, String refType, String refId) {
        apply(userId, accountId, amount, refType, refId, EntryDirection.WITHDRAW);
    }

    @Override
    public synchronized void deposit(long userId, long accountId, BigDecimal amount, String refType, String refId) {
        apply(userId, accountId, amount, refType, refId, EntryDirection.DEPOSIT);
    }

    private void apply(long userId, long accountId, BigDecimal amount, String refType, String refId,
                       EntryDirection direction) {
        EntryRules.validate(amount, refType, refId, direction); // 與真實作同一套檢查

        BigDecimal balance = requireOwned(userId, accountId);

        String key = accountId + "|" + refType + "|" + refId + "|" + direction;
        BigDecimal previous = applied.get(key);
        if (previous != null) {
            if (previous.compareTo(amount) == 0) {
                return; // 重送：視為成功，不再動錢
            }
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
        }

        if (direction == EntryDirection.WITHDRAW) {
            if (balance.compareTo(amount) < 0) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
            }
            balances.put(accountId, balance.subtract(amount));
        } else {
            balances.put(accountId, balance.add(amount));
        }
        applied.put(key, amount);
    }

    @Override
    public synchronized BigDecimal getBalance(long userId, long accountId) {
        return requireOwned(userId, accountId);
    }

    @Override
    public synchronized List<AccountSummary> listAccounts(long userId) {
        List<AccountSummary> result = new ArrayList<>();
        // TreeMap：依帳戶 id 排序，與真實作的 ORDER BY id 一致
        for (Map.Entry<Long, BigDecimal> e : new TreeMap<>(balances).entrySet()) {
            if (owners.get(e.getKey()) == userId) { // Long 與 long 比較會自動拆箱
                result.add(new AccountSummary(e.getKey(), names.get(e.getKey()), e.getValue()));
            }
        }
        return result;
    }

    /** 帳戶不存在、或不屬於這位使用者，都回同一個錯誤，與真實作一致。 */
    private BigDecimal requireOwned(long userId, long accountId) {
        Long owner = owners.get(accountId);
        if (owner == null || owner != userId) {
            throw new BusinessException(ErrorCode.ACCOUNT_NOT_FOUND);
        }
        return balances.get(accountId);
    }
}
