package com.example.wallet.reconciliation;

import com.example.wallet.auth.CurrentUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reconciliation")
public class ReconciliationController {

    private final ReconciliationService reconciliationService;

    public ReconciliationController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    /**
     * GET /api/reconciliation
     * 用 GET 而不是 POST：對帳只是「檢查」，不會改變任何資料。
     * 對帳範圍是「目前登入者自己的帳戶」，所以不會看到別人的資料。
     */
    @GetMapping
    public ReconciliationResponse reconcile() {
        return reconciliationService.reconcile(CurrentUser.id());
    }
}
