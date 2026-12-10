package com.example.wallet.account;

import java.math.BigDecimal;
import java.util.List;

/**
 * ★ 給組員的唯一入口 ★
 *
 * 所有會動到「帳戶餘額」的操作，一律從這裡進來。組員的程式不可以：
 *   - 直接 UPDATE account SET balance = ...
 *   - 自己用 AccountRepository / Account Entity 改餘額
 *   - 自己寫入 ledger_entry
 * 因為「扣款 + 寫流水帳 + 擋重複」必須由同一個地方一起做，對帳才算得出來。
 *
 * interface（介面）= 只寫「有哪些功能、要傳什麼」，不寫內部怎麼做。
 * 組員只依賴這張清單，我這邊內部怎麼改都不會影響他們。
 *
 * 這個介面有兩個實作，用 Spring Profile 切換：
 *   AccountServiceImpl   真正的實作（預設）
 *   FakeAccountService   記憶體版假實作，啟動時加 --spring.profiles.active=fake-account，不碰資料庫
 *
 * 關於 userId：每個方法第一個參數都是「這件事是替哪位使用者做的」。
 *   - userId 要由「登入資訊」取得（Controller 裡呼叫 CurrentUser.id()），絕對不要用前端傳來的值，前端的值可以被竄改
 *   - Service 內部不碰登入狀態，所以單元測試、排程（例如每月自動扣房貸）都能直接呼叫
 *   - 帳戶不存在，或不屬於這個 userId，一律丟 ACCOUNT_NOT_FOUND（別人試探時分不出是哪一種）
 *
 * 共同規則（兩個實作一致）：
 *   1. amount 一律傳「正數」，最多 2 位小數；扣款或入帳由方法名稱決定
 *   2. refType 只能用 RefType 裡的常數；withdraw 只收 STOCK_BUY、MORTGAGE_PAYMENT；deposit 只收 STOCK_SELL、HOUSE_SALE
 *   3. refId = 你那邊這張單的編號（例如股票訂單號），不可空白。
 *      同一個帳戶 + refType + refId + 方向「只會生效一次」：重送同一張單不會重複扣款（冪等），
 *      但若 refId 相同、金額不同，會丟 IDEMPOTENCY_KEY_CONFLICT
 *   4. 失敗一律丟 BusinessException（RuntimeException）。若你的方法有 @Transactional，例外往外傳，
 *      你建立的單也會一起 rollback。請不要 catch 之後吞掉
 *   5. 不需要自己開交易：我的方法會「加入」你已經開的交易，兩邊一起成功或一起失敗
 *   6. 每次 withdraw / deposit 我會同時對 SYSTEM 帳戶記一筆相反的分錄（複式記帳），
 *      所以 SYSTEM 帳戶的那一列會被鎖到你的交易結束。請盡量「把 withdraw / deposit 放在交易的最後面」，
 *      並避免在同一個交易裡做耗時的事（例如呼叫外部服務），否則會拖慢所有人的動帳
 */
public interface AccountService {

    /** 扣款（買股票、繳房貸）。餘額不足丟 INSUFFICIENT_BALANCE。 */
    void withdraw(long userId, long accountId, BigDecimal amount, String refType, String refId);

    /** 入帳（賣股票、賣房收益）。 */
    void deposit(long userId, long accountId, BigDecimal amount, String refType, String refId);

    /**
     * 查餘額，只能拿來「顯示」或「提示」，不能拿來當「錢夠不夠」的最終判斷：
     * 查餘額和扣款之間有空檔，兩個請求同時進來都會看到夠，結果都去扣。
     * 正確做法是直接呼叫 withdraw，由它在內部（鎖定之後）檢查餘額，不足時接住例外即可。
     */
    BigDecimal getBalance(long userId, long accountId);

    /** 列出這位使用者的所有帳戶，讓他選「要從哪個帳戶付款」。同樣只用來顯示。 */
    List<AccountSummary> listAccounts(long userId);
}
