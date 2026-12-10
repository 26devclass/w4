package com.example.wallet.transfer;

import com.example.wallet.auth.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    /** POST /api/transfers：在「我自己的」兩個帳戶之間轉帳。重複請求（同 key）也回 200，用 replayed 欄位區分。 */
    @PostMapping
    public TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        return transferService.transfer(CurrentUser.id(), request);
    }
}
