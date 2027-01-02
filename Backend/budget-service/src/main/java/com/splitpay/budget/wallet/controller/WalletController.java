package com.splitpay.budget.wallet.controller;

import com.splitpay.budget.wallet.dto.MemberTransferRequest;
import com.splitpay.budget.wallet.dto.PageResponse;
import com.splitpay.budget.wallet.dto.TopUpRequest;
import com.splitpay.budget.wallet.dto.TransactionResponse;
import com.splitpay.budget.wallet.dto.WalletSummaryResponse;
import com.splitpay.budget.wallet.entity.Direction;
import com.splitpay.budget.wallet.entity.TransactionType;
import com.splitpay.budget.security.CurrentUserProvider;
import com.splitpay.budget.wallet.service.WalletOperations;
import com.splitpay.budget.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Wallet of the signed-in user: the only wallet addresses the gateway exposes. */
@RestController
@RequestMapping("/api/wallets/me")
@RequiredArgsConstructor
@Tag(name = "My wallet")
public class WalletController {

    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final CurrentUserProvider currentUser;
    private final WalletService walletService;
    private final WalletOperations operations;

    @GetMapping
    @Operation(summary = "Balance and totals of the current month")
    public WalletSummaryResponse summary() {
        return walletService.summary(currentUser.requireUserId());
    }

    @GetMapping("/transactions")
    @Operation(summary = "Activity, most recent first")
    public PageResponse<TransactionResponse> transactions(
            @RequestParam(required = false) Direction direction,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return walletService.history(currentUser.requireUserId(), direction, type, page, size);
    }

    @PostMapping("/topups")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add money (simulated payment)")
    public WalletSummaryResponse topUp(
            @Valid @RequestBody TopUpRequest request,
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey) {
        return operations.topUp(currentUser.requireUserId(), request.amount(), idempotencyKey);
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Send money to another member")
    public WalletSummaryResponse transfer(
            @Valid @RequestBody MemberTransferRequest request,
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey) {
        return operations.transferToMember(currentUser.requireUserId(), request, idempotencyKey);
    }
}
