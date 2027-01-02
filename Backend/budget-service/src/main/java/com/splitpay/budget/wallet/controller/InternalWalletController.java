package com.splitpay.budget.wallet.controller;

import com.splitpay.budget.wallet.dto.RepaymentTransferRequest;
import com.splitpay.budget.wallet.dto.RepaymentTransferResponse;
import com.splitpay.budget.wallet.dto.SavingsDebitRequest;
import com.splitpay.budget.wallet.dto.SavingsDebitResponse;
import com.splitpay.budget.wallet.dto.WalletBalanceResponse;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import com.splitpay.budget.security.CurrentUserProvider;
import com.splitpay.budget.wallet.service.WalletOperations;
import com.splitpay.budget.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Called by the other services through Eureka, never through the gateway. */
@RestController
@RequestMapping("/api/wallets")
@RequiredArgsConstructor
@Tag(name = "Internal")
public class InternalWalletController {

    private final CurrentUserProvider currentUser;
    private final WalletService walletService;
    private final WalletOperations operations;

    /**
     * Balance shown by account-service in {@code GET /api/users/me}. It must not read the current user:
     * that would call {@code GET /api/users/me} again, without end.
     */
    @GetMapping("/by-user/{userId}")
    @Operation(summary = "Balance of a user (account-service)")
    public WalletBalanceResponse byUser(@PathVariable UUID userId) {
        return WalletBalanceResponse.of(walletService.getOrCreate(userId));
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Debt repayment (settlement-service)")
    public RepaymentTransferResponse repay(@Valid @RequestBody RepaymentTransferRequest request) {
        UUID transactionId = operations.repay(currentUser.requireUserId(), request);
        return new RepaymentTransferResponse(transactionId, "ACCEPTED");
    }

    @PostMapping("/savings-debits")
    @Operation(summary = "Savings contribution of the caller (savings-service)")
    public SavingsDebitResponse debitSavings(@Valid @RequestBody SavingsDebitRequest request) {
        WalletTransaction paid = walletService.debitSavings(currentUser.requireUserId(), request.contributionId(),
                request.goalId(), request.goalName(), request.amount());
        return new SavingsDebitResponse(paid.getId(), paid.getBalanceAfter());
    }
}
