package tn.esprit.splitpay.settlement.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.dto.CompensationRequest;
import tn.esprit.splitpay.settlement.dto.CompensationResponse;
import tn.esprit.splitpay.settlement.dto.ReliabilityResponse;
import tn.esprit.splitpay.settlement.dto.SimplificationResponse;
import tn.esprit.splitpay.settlement.security.CurrentUserProvider;
import tn.esprit.splitpay.settlement.service.CompensationService;
import tn.esprit.splitpay.settlement.service.GroupInsightService;
import tn.esprit.splitpay.settlement.service.OptimisticRetry;

/** Phase 11 evolutions. All are triggered by a user action, never run in the background. */
@RestController
@RequestMapping("/api/settlements/groups/{groupId}")
@RequiredArgsConstructor
public class GroupController {

    private final CompensationService compensationService;
    private final GroupInsightService insightService;
    private final CurrentUserProvider currentUser;
    private final OptimisticRetry retry;

    /** Offset two opposite debts (A owes B / B owes A). No money moves. */
    @PostMapping("/compensations")
    public CompensationResponse compensate(@PathVariable Long groupId,
                                           @Valid @RequestBody CompensationRequest request) {
        Long userId = currentUser.currentUserId();
        return retry.run(() -> compensationService.compensate(userId, groupId, request));
    }

    /** Suggested transfers that would clear the group with the fewest payments. Read-only. */
    @GetMapping("/simplification")
    public SimplificationResponse simplification(@PathVariable Long groupId) {
        return insightService.simplify(currentUser.currentUserId(), groupId);
    }

    /** Per member: share of settled debts paid on time. Read-only, computed by a query. */
    @GetMapping("/reliability")
    public ReliabilityResponse reliability(@PathVariable Long groupId) {
        return insightService.reliability(currentUser.currentUserId(), groupId);
    }
}
