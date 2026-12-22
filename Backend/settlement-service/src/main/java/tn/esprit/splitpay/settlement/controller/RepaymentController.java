package tn.esprit.splitpay.settlement.controller;

import java.util.UUID;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.dto.CreateRepaymentRequest;
import tn.esprit.splitpay.settlement.dto.RepaymentResponse;
import tn.esprit.splitpay.settlement.dto.UpdateRepaymentRequest;
import tn.esprit.splitpay.settlement.entity.PaymentMethod;
import tn.esprit.splitpay.settlement.security.CurrentUserProvider;
import tn.esprit.splitpay.settlement.service.OptimisticRetry;
import tn.esprit.splitpay.settlement.service.RepaymentService;

import java.util.List;

@RestController
@RequestMapping("/api/settlements")
@RequiredArgsConstructor
public class RepaymentController {

    private final RepaymentService repaymentService;
    private final CurrentUserProvider currentUser;
    private final OptimisticRetry retry;

    /** WALLET -> 202 Accepted (the transfer finishes later); CASH -> 201 Created. */
    @PostMapping("/debts/{id}/repayments")
    public ResponseEntity<RepaymentResponse> create(@PathVariable Long id,
                                                    @Valid @RequestBody CreateRepaymentRequest request) {
        UUID userId = currentUser.currentUserId();
        RepaymentResponse body = retry.run(() -> repaymentService.create(userId, id, request));
        HttpStatus status = body.paymentMethod() == PaymentMethod.WALLET ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(body);
    }

    @GetMapping("/debts/{id}/repayments")
    public List<RepaymentResponse> history(@PathVariable Long id) {
        return repaymentService.listForDebt(currentUser.currentUserId(), id);
    }

    @GetMapping("/repayments/{id}")
    public RepaymentResponse get(@PathVariable Long id) {
        return repaymentService.get(currentUser.currentUserId(), id);
    }

    @PatchMapping("/repayments/{id}")
    public RepaymentResponse modify(@PathVariable Long id, @Valid @RequestBody UpdateRepaymentRequest request) {
        UUID userId = currentUser.currentUserId();
        return retry.run(() -> repaymentService.modify(userId, id, request));
    }

    @PostMapping("/repayments/{id}/cancel")
    public RepaymentResponse cancel(@PathVariable Long id) {
        return repaymentService.cancel(currentUser.currentUserId(), id);
    }

    @PostMapping("/repayments/{id}/confirm")
    public RepaymentResponse confirm(@PathVariable Long id) {
        UUID userId = currentUser.currentUserId();
        return retry.run(() -> repaymentService.confirm(userId, id));
    }

    @PostMapping("/repayments/{id}/reject")
    public RepaymentResponse reject(@PathVariable Long id) {
        return repaymentService.reject(currentUser.currentUserId(), id);
    }
}
