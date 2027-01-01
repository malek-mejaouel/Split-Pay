package tn.esprit.splitpay.settlement.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.dto.DebtResponse;
import tn.esprit.splitpay.settlement.dto.UpdateDebtRequest;
import tn.esprit.splitpay.settlement.service.DebtService;
import tn.esprit.splitpay.settlement.service.OptimisticRetry;

import java.util.List;

/** Admin workspace: every debt of the application. ROLE_ADMIN only, enforced by SecurityConfig. */
@Slf4j
@RestController
@RequestMapping("/api/settlements/admin/debts")
@RequiredArgsConstructor
public class AdminDebtController {

    private final DebtService debtService;
    private final OptimisticRetry retry;

    @GetMapping
    public List<DebtResponse> list() {
        return debtService.listAll();
    }

    /** One debt with its repayments. */
    @GetMapping("/{id}")
    public DebtResponse get(@PathVariable Long id) {
        return debtService.getAsAdmin(id);
    }

    @PatchMapping("/{id}")
    public DebtResponse update(@PathVariable Long id, @Valid @RequestBody UpdateDebtRequest request,
                               Authentication admin) {
        DebtResponse updated = retry.run(() -> debtService.updateAsAdmin(id, request));
        log.info("Admin {} updated debt {}", admin.getName(), id);
        return updated;
    }

    @PostMapping("/{id}/cancel")
    public DebtResponse cancel(@PathVariable Long id, Authentication admin) {
        DebtResponse cancelled = retry.run(() -> debtService.cancelAsAdmin(id));
        log.info("Admin {} cancelled debt {}", admin.getName(), id);
        return cancelled;
    }
}
