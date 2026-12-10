package com.example.wallet.reconciliation;

import com.example.wallet.account.AccountRepository;
import com.example.wallet.ledger.EntryDirection;
import com.example.wallet.ledger.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ReconciliationService {

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public ReconciliationService(AccountRepository accountRepository, LedgerEntryRepository ledgerEntryRepository) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /**
     * 對帳要連續做好幾次查詢。若中途剛好有人轉帳，各次查詢看到不同時間點的資料，就會誤報不平衡。
     * 用 REPEATABLE_READ（可重複讀）：整個交易讀到的是「同一個時間點的快照」，幾次查詢互相一致。
     * readOnly = true：只讀，不會鎖任何帳戶，不影響轉帳與組員動帳的效能。
     *
     * @param userId 「你自己的帳戶」那一層只對這位使用者對帳；全系統那一層只回傳是否通過
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReconciliationResponse reconcile(Long userId) {
        // ---- 你自己的帳戶 ----
        BigDecimal totalBalance = zeroIfNull(accountRepository.sumBalancesByUserId(userId));
        List<Long> mismatched = accountRepository.findMismatchedAccountIds(userId);
        List<RefTypeSummary> byRefType = ledgerEntryRepository.summarizeByRefType(userId).stream()
                .map(RefTypeSummary::from)
                .toList();

        // ---- 全系統 ----
        // 比大小一律用 compareTo，不要用 equals（equals 會連小數位數一起比：0.00 ≠ 0）
        BigDecimal allBalances = zeroIfNull(accountRepository.sumAllBalances());
        BigDecimal totalWithdraw = zeroIfNull(ledgerEntryRepository.sumAmountByDirection(EntryDirection.WITHDRAW));
        BigDecimal totalDeposit = zeroIfNull(ledgerEntryRepository.sumAmountByDirection(EntryDirection.DEPOSIT));
        boolean systemBalanced = allBalances.compareTo(BigDecimal.ZERO) == 0
                && totalWithdraw.compareTo(totalDeposit) == 0
                && accountRepository.findAllMismatchedAccountIds().isEmpty();

        boolean balanced = mismatched.isEmpty() && systemBalanced;
        return new ReconciliationResponse(balanced, totalBalance, mismatched, systemBalanced, byRefType);
    }

    // SUM 在沒有資料時回傳 null，轉成 0 避免 NullPointerException
    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
