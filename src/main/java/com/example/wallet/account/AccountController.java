package com.example.wallet.account;

import com.example.wallet.auth.CurrentUser;
import com.example.wallet.ledger.LedgerEntryResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller：接收 HTTP 請求，轉給 Service，把結果以 JSON 回傳。這層不放業務規則。
 * 所有網址都需要登入（SecurityConfig），並且只會處理「目前登入者」自己的帳戶。
 */
@RestController                   // = @Controller + 回傳值自動轉 JSON
@RequestMapping("/api/accounts")  // 這個類別底下所有網址都以 /api/accounts 開頭
public class AccountController {

    private final AccountManagementService accountService;

    public AccountController(AccountManagementService accountService) {
        this.accountService = accountService;
    }

    /** GET /api/accounts：列出我的所有帳戶。 */
    @GetMapping
    public List<AccountResponse> list() {
        return accountService.list(CurrentUser.id());
    }

    /** POST /api/accounts：開戶（名稱由使用者自己取）。 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED) // 成功時回 201（已建立），而不是預設的 200
    public AccountResponse open(@Valid @RequestBody CreateAccountRequest request) {
        // @RequestBody：把請求內容的 JSON 轉成 CreateAccountRequest 物件
        // @Valid：啟動 CreateAccountRequest 上寫的驗證註解
        return accountService.open(CurrentUser.id(), request.name());
    }

    /** GET /api/accounts/{id}/balance：查餘額。 */
    @GetMapping("/{id}/balance")
    public BalanceResponse balance(@PathVariable("id") Long id) { // @PathVariable：取出網址中的 {id}
        return accountService.getBalance(CurrentUser.id(), id);
    }

    /** GET /api/accounts/{id}/transactions?limit=20：查交易明細。 */
    @GetMapping("/{id}/transactions")
    public List<LedgerEntryResponse> transactions(
            @PathVariable("id") Long id,
            @RequestParam(name = "limit", defaultValue = "20") int limit) { // @RequestParam：取 ?limit=20，沒傳就用 20
        return accountService.getTransactions(CurrentUser.id(), id, limit);
    }
}
