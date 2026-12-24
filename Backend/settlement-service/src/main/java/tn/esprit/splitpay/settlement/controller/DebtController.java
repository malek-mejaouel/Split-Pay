package tn.esprit.splitpay.settlement.controller;

import java.util.UUID;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.dto.*;
import tn.esprit.splitpay.settlement.entity.DebtStatus;
import tn.esprit.splitpay.settlement.security.CurrentUserProvider;
import tn.esprit.splitpay.settlement.service.BalanceService;
import tn.esprit.splitpay.settlement.service.DebtRole;
import tn.esprit.splitpay.settlement.service.DebtService;
import tn.esprit.splitpay.settlement.service.OptimisticRetry;

import java.util.List;

@RestController
@RequestMapping("/api/settlements")
@RequiredArgsConstructor
public class DebtController {

    private final DebtService debtService;
    private final BalanceService balanceService;
    private final CurrentUserProvider currentUser;
    private final OptimisticRetry retry;

    /** Create a manual debt; the caller is the creditor. */
    @PostMapping("/debts")
    @ResponseStatus(HttpStatus.CREATED)
    public DebtResponse create(@Valid @RequestBody CreateDebtRequest request) {
        return debtService.create(currentUser.currentUserId(), request);
    }

    @GetMapping("/debts")
    public List<DebtResponse> list(@RequestParam(required = false) UUID groupId,
                                   @RequestParam(required = false) DebtStatus status,
                                   @RequestParam(required = false) DebtRole role) {
        return debtService.list(currentUser.currentUserId(), groupId, status, role);
    }

    @GetMapping("/debts/{id}")
    public DebtResponse get(@PathVariable Long id) {
        return debtService.get(currentUser.currentUserId(), id);
    }

    @PatchMapping("/debts/{id}")
    public DebtResponse update(@PathVariable Long id, @Valid @RequestBody UpdateDebtRequest request) {
        UUID userId = currentUser.currentUserId();
        return retry.run(() -> debtService.update(userId, id, request));
    }

    @PostMapping("/debts/{id}/cancel")
    public DebtResponse cancel(@PathVariable Long id) {
        UUID userId = currentUser.currentUserId();
        return retry.run(() -> debtService.cancel(userId, id));
    }

    @GetMapping("/groups/{groupId}/balance")
    public BalanceResponse balance(@PathVariable UUID groupId) {
        return balanceService.groupBalance(currentUser.currentUserId(), groupId);
    }
}
