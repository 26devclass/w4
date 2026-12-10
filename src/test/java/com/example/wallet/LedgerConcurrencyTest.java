package com.example.wallet;

import com.example.wallet.account.AccountManagementService;
import com.example.wallet.account.AccountRepository;
import com.example.wallet.account.AccountService;
import com.example.wallet.account.AccountSummary;
import com.example.wallet.common.BusinessException;
import com.example.wallet.common.ErrorCode;
import com.example.wallet.ledger.EntryDirection;
import com.example.wallet.ledger.LedgerEntryRepository;
import com.example.wallet.ledger.RefType;
import com.example.wallet.reconciliation.ReconciliationService;
import com.example.wallet.transfer.TransferRequest;
import com.example.wallet.transfer.TransferResponse;
import com.example.wallet.transfer.TransferService;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 併發與規則測試：證明「同時轉帳 / 同時動帳」時餘額不會錯、不會死鎖、不會重複扣款，
 * 而且使用者碰不到別人的帳戶。
 *
 * AccountService 的每個方法都明確傳入 userId，所以這裡不需要模擬登入，直接傳數字就能測。
 *
 * @SpringBootTest：啟動完整的 Spring 應用（含連線真正的 MySQL），所以測試前請先確認 db 容器在跑。
 * 種子資料（V3）：
 *   使用者 1 = system：帳戶 1 SYSTEM（餘額為負，是記帳的對手方）
 *   使用者 2 = demo  ：帳戶 2 活存、3 證券交割戶、4 房貸扣款戶
 *   使用者 3 = guest ：帳戶 5 訪客活存
 * 每個測試的淨變動都是 0（扣多少、補回多少），所以可以重複執行。
 */
@SpringBootTest
class LedgerConcurrencyTest {

    private static final long DEMO_USER = 2L;
    private static final long GUEST_USER = 3L;
    private static final long SYSTEM_ACCOUNT = 1L; // SYSTEM 帳戶（對手方）
    private static final long CHECKING = 2L;       // demo 的活存
    private static final long BROKERAGE = 3L;      // demo 的證券交割戶
    private static final long GUEST_ACCOUNT = 5L;  // guest 的帳戶（demo 不該碰得到）

    // @Autowired：請 Spring 把 Bean 塞進來（測試類別用欄位注入最方便）
    @Autowired private TransferService transferService;
    @Autowired private AccountService accountService; // 介面；沒啟用 fake-account，注入的是真實作
    @Autowired private AccountManagementService accountManagementService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private LedgerEntryRepository ledgerEntryRepository;
    @Autowired private ReconciliationService reconciliationService;

    // ==================== 轉帳 ====================

    @Test
    void 雙向同時轉帳_不死鎖且餘額正確() throws Exception {
        BigDecimal aBefore = balanceOf(CHECKING);
        BigDecimal bBefore = balanceOf(BROKERAGE);
        long entriesBefore = ledgerEntryRepository.count();

        int n = 20; // A→B 20 筆、B→A 20 筆，每筆 10 元，共 40 筆同時衝
        ExecutorService pool = Executors.newFixedThreadPool(16); // 16 個執行緒的執行緒池
        CountDownLatch startGun = new CountDownLatch(1);          // 起跑槍：所有執行緒先等著，槍響才一起開始
        List<Future<TransferResponse>> futures = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            futures.add(pool.submit(transferTask(startGun, CHECKING, BROKERAGE, "10.00")));
            futures.add(pool.submit(transferTask(startGun, BROKERAGE, CHECKING, "10.00")));
        }
        startGun.countDown(); // 槍響！

        for (Future<TransferResponse> f : futures) {
            f.get(30, TimeUnit.SECONDS); // 任何一筆丟出例外（含死鎖）或逾時，這裡就會讓測試失敗
        }
        pool.shutdown();

        // 兩邊轉的金額相同，所以餘額應該完全不變。isEqualByComparingTo 是 AssertJ 的 compareTo 寫法
        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(aBefore);
        assertThat(balanceOf(BROKERAGE)).isEqualByComparingTo(bBefore);
        // 40 筆轉帳 × 每筆 2 列分錄
        assertThat(ledgerEntryRepository.count() - entriesBefore).isEqualTo(n * 2L * 2L);
        assertThat(reconciliationService.reconcile(DEMO_USER).balanced()).isTrue();
    }

    @Test
    void 同一個冪等Key同時送出十次_只會轉一次() throws Exception {
        BigDecimal before = balanceOf(CHECKING);
        String sameKey = "idem-" + UUID.randomUUID();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<TransferResponse>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                startGun.await();
                return transferService.transfer(DEMO_USER,
                        new TransferRequest(CHECKING, BROKERAGE, new BigDecimal("10.00"), sameKey));
            }));
        }
        startGun.countDown();

        Set<String> transferNos = new HashSet<>();
        int firstTimeCount = 0;
        for (Future<TransferResponse> f : futures) {
            TransferResponse r = f.get(30, TimeUnit.SECONDS);
            transferNos.add(r.transferNo());
            if (!r.replayed()) {
                firstTimeCount++;
            }
        }
        pool.shutdown();

        assertThat(transferNos).hasSize(1);       // 十個回應的交易序號都相同
        assertThat(firstTimeCount).isEqualTo(1);  // 只有一個是「真的轉了」，其餘都是重送
        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before.subtract(new BigDecimal("10.00")));

        // 還原：轉回 10 元，讓測試可重複執行
        transferService.transfer(DEMO_USER,
                new TransferRequest(BROKERAGE, CHECKING, new BigDecimal("10.00"), "undo-" + sameKey));
        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before);
    }

    @Test
    void 轉帳餘額不足_丟出業務例外且餘額不變() {
        BigDecimal before = balanceOf(CHECKING);

        assertErrorCode(() -> transferService.transfer(DEMO_USER,
                new TransferRequest(CHECKING, BROKERAGE, new BigDecimal("99999999.00"), "poor-" + UUID.randomUUID())),
                ErrorCode.INSUFFICIENT_BALANCE);

        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before); // rollback 後沒有被扣
    }

    @Test
    void 轉帳到別人的帳戶_視為帳戶不存在() {
        BigDecimal before = balanceOf(CHECKING);
        BigDecimal guestBefore = balanceOf(GUEST_ACCOUNT);

        assertErrorCode(() -> transferService.transfer(DEMO_USER,
                new TransferRequest(CHECKING, GUEST_ACCOUNT, new BigDecimal("10.00"), "steal-" + UUID.randomUUID())),
                ErrorCode.ACCOUNT_NOT_FOUND);

        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before);
        assertThat(balanceOf(GUEST_ACCOUNT)).isEqualByComparingTo(guestBefore);
    }

    @Test
    void 不能把SYSTEM帳戶當轉出方() {
        BigDecimal systemBefore = balanceOf(SYSTEM_ACCOUNT);

        // SYSTEM 屬於 system 使用者，demo 連鎖都鎖不到 → 視為帳戶不存在
        assertErrorCode(() -> transferService.transfer(DEMO_USER,
                new TransferRequest(SYSTEM_ACCOUNT, CHECKING, new BigDecimal("10.00"), "print-" + UUID.randomUUID())),
                ErrorCode.ACCOUNT_NOT_FOUND);
        // 也不能直接對 SYSTEM 帳戶 deposit（它不是 demo 的帳戶）
        assertErrorCode(() -> accountService.deposit(DEMO_USER, SYSTEM_ACCOUNT, new BigDecimal("10.00"),
                RefType.STOCK_SELL, "TEST-" + UUID.randomUUID()), ErrorCode.ACCOUNT_NOT_FOUND);

        assertThat(balanceOf(SYSTEM_ACCOUNT)).isEqualByComparingTo(systemBefore);
    }

    // ==================== 給組員用的 withdraw / deposit ====================

    @Test
    void withdraw同一張單重送_只扣一次_同單不同金額則衝突() {
        BigDecimal before = balanceOf(CHECKING);
        BigDecimal systemBefore = balanceOf(SYSTEM_ACCOUNT);
        long entriesBefore = ledgerEntryRepository.count();
        String orderNo = "TEST-" + UUID.randomUUID();

        accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("100.00"), RefType.STOCK_BUY, orderNo);
        accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("100.00"), RefType.STOCK_BUY, orderNo); // 重送：不再扣

        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before.subtract(new BigDecimal("100.00")));
        // 複式記帳：SYSTEM 那邊同時增加 100
        assertThat(balanceOf(SYSTEM_ACCOUNT)).isEqualByComparingTo(systemBefore.add(new BigDecimal("100.00")));
        assertThat(ledgerEntryRepository.count() - entriesBefore).isEqualTo(2); // 一筆資金移動 = 兩列流水帳

        // 同一張單、金額不同 → 衝突
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("200.00"),
                RefType.STOCK_BUY, orderNo), ErrorCode.IDEMPOTENCY_KEY_CONFLICT);

        // 還原：賣出入帳 100（另一張單）
        accountService.deposit(DEMO_USER, CHECKING, new BigDecimal("100.00"),
                RefType.STOCK_SELL, "TEST-" + UUID.randomUUID());
        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before);
        assertThat(balanceOf(SYSTEM_ACCOUNT)).isEqualByComparingTo(systemBefore); // 補回後 SYSTEM 也回到原值
        assertThat(reconciliationService.reconcile(DEMO_USER).balanced()).isTrue();
    }

    @Test
    void 同一張單同時withdraw十次_只扣一次() throws Exception {
        BigDecimal before = balanceOf(CHECKING);
        String orderNo = "TEST-" + UUID.randomUUID();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit((Callable<Object>) () -> {
                startGun.await();
                accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("50.00"),
                        RefType.MORTGAGE_PAYMENT, orderNo);
                return null;
            }));
        }
        startGun.countDown();
        for (Future<Object> f : futures) {
            f.get(30, TimeUnit.SECONDS); // 重送都應該「成功」（視為已處理），不應丟例外
        }
        pool.shutdown();

        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before.subtract(new BigDecimal("50.00")));
        assertThat(ledgerEntryRepository.findByAccountIdAndRefTypeAndRefIdAndDirection(
                CHECKING, RefType.MORTGAGE_PAYMENT, orderNo, EntryDirection.WITHDRAW)).isPresent();

        accountService.deposit(DEMO_USER, CHECKING, new BigDecimal("50.00"),
                RefType.HOUSE_SALE, "TEST-" + UUID.randomUUID());
        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before);
    }

    @Test
    void 多張不同單同時withdraw_全系統對帳仍平衡() throws Exception {
        BigDecimal before = balanceOf(CHECKING);
        BigDecimal systemBefore = balanceOf(SYSTEM_ACCOUNT);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit((Callable<Object>) () -> {
                startGun.await();
                // 每個任務一張不同的單：10 個執行緒都要搶同一個 SYSTEM 帳戶的鎖，會排隊但不會死鎖
                accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("10.00"),
                        RefType.STOCK_BUY, "TEST-" + UUID.randomUUID());
                return null;
            }));
        }
        startGun.countDown();
        for (Future<Object> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before.subtract(new BigDecimal("100.00")));
        assertThat(balanceOf(SYSTEM_ACCOUNT)).isEqualByComparingTo(systemBefore.add(new BigDecimal("100.00")));
        assertThat(reconciliationService.reconcile(DEMO_USER).systemBalanced()).isTrue();

        // 還原：賣出入帳 100
        accountService.deposit(DEMO_USER, CHECKING, new BigDecimal("100.00"),
                RefType.STOCK_SELL, "TEST-" + UUID.randomUUID());
        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before);
    }

    @Test
    void withdraw的各種拒絕情況() {
        BigDecimal before = balanceOf(CHECKING);

        // 餘額不足
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("99999999.00"),
                RefType.STOCK_BUY, "TEST-" + UUID.randomUUID()), ErrorCode.INSUFFICIENT_BALANCE);
        // 方向與來源對不上：用「賣出」去扣款
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("1.00"),
                RefType.STOCK_SELL, "TEST-" + UUID.randomUUID()), ErrorCode.VALIDATION_FAILED);
        // 金額 0、負數、3 位小數
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, BigDecimal.ZERO,
                RefType.STOCK_BUY, "TEST-" + UUID.randomUUID()), ErrorCode.VALIDATION_FAILED);
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("-5.00"),
                RefType.STOCK_BUY, "TEST-" + UUID.randomUUID()), ErrorCode.VALIDATION_FAILED);
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("1.001"),
                RefType.STOCK_BUY, "TEST-" + UUID.randomUUID()), ErrorCode.VALIDATION_FAILED);
        // refId 空白
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, CHECKING, new BigDecimal("1.00"),
                RefType.STOCK_BUY, " "), ErrorCode.VALIDATION_FAILED);
        // 別人的帳戶：demo 去動 guest 的帳戶
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, GUEST_ACCOUNT, new BigDecimal("1.00"),
                RefType.STOCK_BUY, "TEST-" + UUID.randomUUID()), ErrorCode.ACCOUNT_NOT_FOUND);
        // 不存在的帳戶，回的錯誤和「別人的帳戶」完全一樣，試探的人分不出差別
        assertErrorCode(() -> accountService.withdraw(DEMO_USER, 999999L, new BigDecimal("1.00"),
                RefType.STOCK_BUY, "TEST-" + UUID.randomUUID()), ErrorCode.ACCOUNT_NOT_FOUND);

        assertThat(balanceOf(CHECKING)).isEqualByComparingTo(before); // 全部失敗，餘額不變
    }

    @Test
    void 查餘額與列帳戶_只看得到自己的() {
        // getBalance：別人的帳戶查不到
        assertThat(accountService.getBalance(DEMO_USER, CHECKING)).isEqualByComparingTo(balanceOf(CHECKING));
        assertErrorCode(() -> accountService.getBalance(DEMO_USER, GUEST_ACCOUNT), ErrorCode.ACCOUNT_NOT_FOUND);

        // listAccounts：demo 看得到自己的 3 個帳戶，看不到 SYSTEM 和 guest 的
        List<AccountSummary> mine = accountService.listAccounts(DEMO_USER);
        assertThat(mine).extracting(AccountSummary::id).contains(CHECKING, BROKERAGE);
        assertThat(mine).extracting(AccountSummary::id).doesNotContain(SYSTEM_ACCOUNT, GUEST_ACCOUNT);
        assertThat(accountService.listAccounts(GUEST_USER)).extracting(AccountSummary::id)
                .containsExactly(GUEST_ACCOUNT);
    }

    // ==================== 帳戶名稱 ====================

    // @Transactional 加在「測試方法」上：測試結束時 Spring 會自動 rollback，不會在資料庫留下測試用的帳戶
    @Test
    @Transactional
    void 同一位使用者的帳戶名稱不可重複_不同使用者可以同名() {
        String name = "測試帳戶-" + UUID.randomUUID();
        accountManagementService.open(DEMO_USER, name);

        assertErrorCode(() -> accountManagementService.open(DEMO_USER, name), ErrorCode.ACCOUNT_NAME_TAKEN);
        // guest 取同樣的名字是可以的
        assertThat(accountManagementService.open(GUEST_USER, name).name()).isEqualTo(name);
    }

    // ==================== 小工具 ====================

    private Callable<TransferResponse> transferTask(CountDownLatch startGun, long from, long to, String amount) {
        return () -> {
            startGun.await();
            return transferService.transfer(DEMO_USER,
                    new TransferRequest(from, to, new BigDecimal(amount), UUID.randomUUID().toString())); // 每筆用不同 key
        };
    }

    private BigDecimal balanceOf(long accountId) {
        return accountRepository.findById(accountId).orElseThrow().getBalance();
    }

    private void assertErrorCode(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(expected);
    }
}
