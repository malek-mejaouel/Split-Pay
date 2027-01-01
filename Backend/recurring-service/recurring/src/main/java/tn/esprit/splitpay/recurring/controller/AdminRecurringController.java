package tn.esprit.splitpay.recurring.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.recurring.dto.ActiveRequest;
import tn.esprit.splitpay.recurring.dto.RecurringOccurrenceResponse;
import tn.esprit.splitpay.recurring.dto.RecurringRequest;
import tn.esprit.splitpay.recurring.dto.RecurringResponse;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;
import tn.esprit.splitpay.recurring.service.RecurringService;

import java.util.UUID;

/** Espace d'administration : toutes les récurrences. Réservé à ROLE_ADMIN par SecurityConfig. */
@RestController
@RequestMapping("/api/recurring/admin")
@Validated
public class AdminRecurringController {
    private static final Logger LOGGER = LoggerFactory.getLogger(AdminRecurringController.class);

    private final RecurringService recurringService;
    private final RecurringOccurrenceService occurrenceService;

    public AdminRecurringController(
            RecurringService recurringService, RecurringOccurrenceService occurrenceService) {
        this.recurringService = recurringService;
        this.occurrenceService = occurrenceService;
    }

    @GetMapping
    @Operation(summary = "Lister toutes les récurrences (admin)")
    public Page<RecurringResponse> getAll(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être supérieure ou égale à zéro") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "La taille doit être comprise entre 1 et 100")
            @Max(value = 100, message = "La taille doit être comprise entre 1 et 100") int size) {
        // L'id départage les dates égales : sans lui, une ligne pourrait changer de page.
        return recurringService.getAllAsAdmin(
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une récurrence (admin)")
    public RecurringResponse update(
            @PathVariable UUID id, @Valid @RequestBody RecurringRequest request, Authentication admin) {
        RecurringResponse updated = recurringService.updateAsAdmin(id, request);
        LOGGER.info("Admin {} : récurrence {} modifiée", admin.getName(), id);
        return updated;
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Activer ou désactiver une récurrence (admin)")
    public RecurringResponse setActive(
            @PathVariable UUID id, @Valid @RequestBody ActiveRequest request, Authentication admin) {
        RecurringResponse updated = recurringService.setActiveAsAdmin(id, request.active());
        LOGGER.info("Admin {} : récurrence {} active={}", admin.getName(), id, request.active());
        return updated;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une récurrence et ses échéances (admin)")
    public void delete(@PathVariable UUID id, Authentication admin) {
        recurringService.deleteAsAdmin(id);
        LOGGER.info("Admin {} : récurrence {} supprimée", admin.getName(), id);
    }

    @GetMapping("/{id}/occurrences")
    @Operation(summary = "Lister les échéances d'une récurrence (admin)")
    public Page<RecurringOccurrenceResponse> listOccurrences(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être supérieure ou égale à zéro") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "La taille doit être comprise entre 1 et 100")
            @Max(value = 100, message = "La taille doit être comprise entre 1 et 100") int size) {
        return occurrenceService.listByRuleAsAdmin(id, PageRequest.of(page, size));
    }

    @PostMapping("/occurrences/{occId}/cancel")
    @Operation(summary = "Annuler une échéance (admin, interdit si CREATED)")
    public RecurringOccurrenceResponse cancelOccurrence(@PathVariable UUID occId, Authentication admin) {
        RecurringOccurrenceResponse cancelled = occurrenceService.cancelOccurrenceAsAdmin(occId);
        LOGGER.info("Admin {} : échéance {} annulée", admin.getName(), occId);
        return cancelled;
    }
}
