package com.example.wallet.transfer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    /** 依「轉出帳戶 + 冪等 Key」找既有轉帳，用來判斷這次請求是不是重複送出。 */
    Optional<Transfer> findByFromAccountIdAndIdempotencyKey(Long fromAccountId, String idempotencyKey);
}
