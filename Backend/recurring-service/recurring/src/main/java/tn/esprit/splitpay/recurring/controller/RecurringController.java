package tn.esprit.splitpay.recurring.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
import tn.esprit.splitpay.recurring.dto.OccurrenceRequest;
import tn.esprit.splitpay.recurring.dto.RecurringRequest;
import tn.esprit.splitpay.recurring.dto.RecurringOccurrenceResponse;
import tn.esprit.splitpay.recurring.dto.RecurringResponse;
import tn.esprit.splitpay.recurring.exception.InvalidInputException;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;
import tn.esprit.splitpay.recurring.service.RecurringService;

import java.util.UUID;

@RestController
@RequestMapping("/api/recurring")
@Validated
public class RecurringController {
    private final RecurringService recurringService;
    private final RecurringOccurrenceService occurrenceService;
    private final String serviceClientId;

    public RecurringController(
            RecurringService recurringService,
            RecurringOccurrenceService occurrenceService,
            @Value("${recurring.security.service-client-id:expense-service}") String serviceClientId) {
        this.recurringService = recurringService;
        this.occurrenceService = occurrenceService;
        this.serviceClientId = serviceClientId;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une récurrence")
    public RecurringResponse create(
            @Valid @RequestBody RecurringRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return recurringService.create(request, userId(jwt));
    }

    @GetMapping
    @Operation(summary = "Lister les récurrences d'un groupe")
    public Page<RecurringResponse> getAll(
            @RequestParam UUID groupId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être supérieure ou égale à zéro") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "La taille doit être comprise entre 1 et 100")
            @Max(value = 100, message = "La taille doit être comprise entre 1 et 100") int size) {
        return recurringService.getAll(groupId, PageRequest.of(page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une récurrence")
    public RecurringResponse getById(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        if (isServiceClient(jwt)) {
            return recurringService.getByIdForService(id);
        }
        return recurringService.getById(id, userId(jwt));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une récurrence (titre, description, montant, fréquence, ...)")
    public RecurringResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody RecurringRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return recurringService.update(id, request, userId(jwt));
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Activer ou désactiver une récurrence")
    public RecurringResponse setActive(
            @PathVariable UUID id,
            @Valid @RequestBody ActiveRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return recurringService.setActive(id, request.active(), userId(jwt));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une récurrence")
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        recurringService.delete(id, userId(jwt));
    }

    @GetMapping("/{id}/occurrences")
    @Operation(summary = "Lister les échéances d'une règle récurrente")
    public Page<RecurringOccurrenceResponse> listOccurrences(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être supérieure ou égale à zéro") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "La taille doit être comprise entre 1 et 100")
            @Max(value = 100, message = "La taille doit être comprise entre 1 et 100") int size) {
        return occurrenceService.listByRule(id, userId(jwt), PageRequest.of(page, size));
    }

    @PostMapping("/{id}/occurrences")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une échéance à une règle récurrente")
    public RecurringOccurrenceResponse createOccurrence(
            @PathVariable UUID id,
            @Valid @RequestBody OccurrenceRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return occurrenceService.createOccurrence(id, request, userId(jwt));
    }

    @GetMapping("/occurrences")
    @Operation(summary = "Lister les occurrences du payeur authentifié")
    public Page<RecurringOccurrenceResponse> getOccurrences(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) OccurrenceStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être supérieure ou égale à zéro") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "La taille doit être comprise entre 1 et 100")
            @Max(value = 100, message = "La taille doit être comprise entre 1 et 100") int size) {
        return occurrenceService.getAll(userId(jwt), status, PageRequest.of(page, size));
    }

    @GetMapping("/occurrences/{occId}")
    @Operation(summary = "Consulter une occurrence du payeur authentifié")
    public RecurringOccurrenceResponse getOccurrence(
            @PathVariable UUID occId, @AuthenticationPrincipal Jwt jwt) {
        return occurrenceService.getById(occId, userId(jwt));
    }

    @PutMapping("/occurrences/{occId}")
    @Operation(summary = "Modifier une occurrence (uniquement si PLANNED)")
    public RecurringOccurrenceResponse updateOccurrence(
            @PathVariable UUID occId,
            @Valid @RequestBody OccurrenceRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return occurrenceService.updateOccurrence(occId, request, userId(jwt));
    }

    @PostMapping("/occurrences/{occId}/cancel")
    @Operation(summary = "Annuler une occurrence (interdit si CREATED)")
    public RecurringOccurrenceResponse cancelOccurrence(
            @PathVariable UUID occId, @AuthenticationPrincipal Jwt jwt) {
        return occurrenceService.cancelOccurrence(occId, userId(jwt));
    }

    @PostMapping("/occurrences/{occId}/notify")
    @Operation(summary = "Publier manuellement l'événement RecurringOccurrenceReady")
    public RecurringOccurrenceResponse notifyOccurrence(
            @PathVariable UUID occId, @AuthenticationPrincipal Jwt jwt) {
        return occurrenceService.notifyOccurrence(occId, userId(jwt));
    }

    @PostMapping("/occurrences/{occId}/trigger")
    @Operation(summary = "Déclencher manuellement une occurrence (crée la dépense via expense-service)")
    public RecurringOccurrenceResponse triggerOccurrence(
            @PathVariable UUID occId, @AuthenticationPrincipal Jwt jwt) {
        return occurrenceService.trigger(occId, userId(jwt), jwt.getTokenValue());
    }

    private UUID userId(Jwt jwt) {
        if (jwt == null || jwt.getClaimAsString("sub") == null) {
            throw new InvalidInputException("L'identifiant de l'utilisateur est absent du jeton");
        }
        try {
            return UUID.fromString(jwt.getClaimAsString("sub"));
        } catch (IllegalArgumentException exception) {
            throw new InvalidInputException("L'identifiant de l'utilisateur dans le jeton est invalide");
        }
    }

    private boolean isServiceClient(Jwt jwt) {
        return jwt != null && serviceClientId.equals(jwt.getClaimAsString("azp"));
    }
}
