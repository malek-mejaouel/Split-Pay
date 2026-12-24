package tn.esprit.splitpay.settlement.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.dto.PayableResponse;
import tn.esprit.splitpay.settlement.service.DebtService;

/**
 * Incoming service-to-service endpoint (Wallet -> Settlement, via Eureka).
 * No user check, and NOT routed by the Gateway.
 */
@RestController
@RequestMapping("/internal/debts")
@RequiredArgsConstructor
public class InternalDebtController {

    private final DebtService debtService;

    @GetMapping("/{id}/payable")
    public PayableResponse payable(@PathVariable Long id) {
        return debtService.getPayable(id);
    }
}
