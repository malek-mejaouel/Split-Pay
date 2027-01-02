package com.splitpay.budget.wallet;

import com.splitpay.budget.exception.ApiException;
import com.splitpay.budget.exception.ErrorCode;
import com.splitpay.budget.messaging.EventPublisher;
import com.splitpay.budget.wallet.config.WalletProperties;
import com.splitpay.budget.wallet.entity.TransactionType;
import com.splitpay.budget.wallet.entity.Wallet;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import com.splitpay.budget.wallet.messaging.WalletEventTypes;
import com.splitpay.budget.wallet.repository.WalletRepository;
import com.splitpay.budget.wallet.repository.WalletTransactionRepository;
import com.splitpay.budget.wallet.service.WalletService;
import com.splitpay.budget.wallet.service.WalletService.ExpenseCharge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Money rules of the wallet, on in-memory repositories. */
class WalletServiceTest {

    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private final Map<UUID, Wallet> store = new HashMap<>();
    private final List<WalletTransaction> ledger = new ArrayList<>();
    private final EventPublisher events = mock(EventPublisher.class);
    private WalletService service;

    @BeforeEach
    void setUp() {
        WalletRepository wallets = mock(WalletRepository.class);
        when(wallets.findByUserIdForUpdate(any())).thenAnswer(call -> Optional.ofNullable(store.get(call.getArgument(0))));
        when(wallets.createIfAbsent(any(), any(), anyString())).thenAnswer(call -> {
            Wallet wallet = new Wallet();
            wallet.setId(call.getArgument(0));
            wallet.setUserId(call.getArgument(1));
            wallet.setBalance(BigDecimal.ZERO);
            wallet.setCurrency("TND");
            store.put(call.getArgument(1), wallet);
            return 1;
        });
        WalletTransactionRepository transactions = mock(WalletTransactionRepository.class);
        when(transactions.save(any())).thenAnswer(call -> {
            WalletTransaction transaction = call.getArgument(0);
            ReflectionTestUtils.setField(transaction, "id", UUID.randomUUID());
            ledger.add(transaction);
            return transaction;
        });
        when(transactions.findByReference(any())).thenAnswer(call -> ledger.stream()
                .filter(t -> call.getArgument(0).equals(t.getReference())).toList());
        when(transactions.findByWalletIdAndIdempotencyKey(any(), any())).thenAnswer(call -> ledger.stream()
                .filter(t -> t.getWalletId().equals(call.getArgument(0))
                        && call.getArgument(1).equals(t.getIdempotencyKey())).findFirst());
        service = new WalletService(wallets, transactions, events,
                new WalletProperties("TND", new WalletProperties.TopUp(BigDecimal.TEN, BigDecimal.ONE)));
        service.topUp(ALICE, new BigDecimal("100"), "first");
    }

    @Test
    void theSameTopUpSentTwiceCountsOnce() {
        service.topUp(ALICE, new BigDecimal("100"), "first");
        assertBalance(ALICE, "100");
    }

    @Test
    void aRepaymentMovesTheMoneyOnce() {
        WalletTransaction paid = repay("40", "key");
        WalletTransaction again = repay("40", "key");

        assertThat(again.getId()).isEqualTo(paid.getId());
        assertBalance(ALICE, "60");
        assertBalance(BOB, "40");
    }

    @Test
    void aRepaymentAboveTheBalanceIsRefused() {
        assertThatThrownBy(() -> repay("100.001", "key")).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS));
        assertBalance(ALICE, "100");
    }

    @Test
    void anExpenseIsChargedAdjustedThenRefunded() {
        service.syncExpense(expense(ALICE, "30", true));
        assertBalance(ALICE, "70");

        service.syncExpense(expense(ALICE, "50", true));
        assertBalance(ALICE, "50");

        service.syncExpense(expense(ALICE, "20", true));
        assertBalance(ALICE, "80");

        service.syncExpense(new ExpenseCharge("7", null, null, "Dinner", false, false));
        assertBalance(ALICE, "100");
    }

    @Test
    void theFirstPayerIsRefundedWhenThePayerChanges() {
        service.syncExpense(expense(ALICE, "30", true));
        service.syncExpense(expense(BOB, "30", false));

        assertBalance(ALICE, "100");
        assertThat(store).doesNotContainKey(BOB);
    }

    @Test
    void anExpenseAboveTheBalanceTakesNothingAndWarns() {
        service.syncExpense(expense(ALICE, "130", true));

        assertBalance(ALICE, "100");
        verify(events).publish(eq(WalletEventTypes.WALLET_PAYMENT_FAILED), any());
    }

    @Test
    void anExpenseNotPaidFromTheWalletDoesNothing() {
        service.syncExpense(expense(BOB, "30", false));
        assertThat(store).doesNotContainKey(BOB);
    }

    @Test
    void savingsAreRefundedOnceAndOnlyWhenTaken() {
        UUID paid = UUID.randomUUID();
        service.debitSavings(ALICE, paid, UUID.randomUUID(), "Trip", new BigDecimal("25"));
        assertBalance(ALICE, "75");

        service.refundSavings(ALICE, List.of(paid, UUID.randomUUID()));
        service.refundSavings(ALICE, List.of(paid));

        assertBalance(ALICE, "100");
        assertThat(ledger.get(ledger.size() - 1).getType()).isEqualTo(TransactionType.REFUND);
    }

    private WalletTransaction repay(String amount, String key) {
        return service.repay(ALICE, BOB, new BigDecimal(amount), "TND", "REPAYMENT-1", key);
    }

    private static ExpenseCharge expense(UUID payer, String amount, boolean paidFromWallet) {
        return new ExpenseCharge("7", payer, new BigDecimal(amount), "Dinner", false, paidFromWallet);
    }

    private void assertBalance(UUID user, String expected) {
        assertThat(store.get(user).getBalance()).isEqualByComparingTo(expected);
    }
}
