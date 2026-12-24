package com.splitpay.savings.controller;

import com.splitpay.savings.dto.ContributionCreateRequest;
import com.splitpay.savings.dto.ContributionResponse;
import com.splitpay.savings.dto.ContributionStatusRequest;
import com.splitpay.savings.dto.ContributionUpdateRequest;
import com.splitpay.savings.dto.PageResponse;
import com.splitpay.savings.dto.error.ErrorResponse;
import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.security.CurrentUserProvider;
import com.splitpay.savings.service.SavingsContributionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Contributions", description = "Contributions rattachees aux objectifs d'epargne")
public class SavingsContributionController {

    private final SavingsContributionService contributionService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping("/api/savings/goals/{goalId}/contributions")
    @Operation(summary = "Enregistrer une contribution en attente")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Contribution creee"),
            @ApiResponse(responseCode = "400", description = "Donnees invalides",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Objectif introuvable")
    })
    public ResponseEntity<ContributionResponse> create(
            @PathVariable UUID goalId,
            @Valid @RequestBody ContributionCreateRequest request) {
        ContributionResponse created = contributionService.create(
                currentUserProvider.requireUserId(), goalId, request);
        return ResponseEntity.created(URI.create("/api/savings/contributions/" + created.id())).body(created);
    }

    @GetMapping("/api/savings/goals/{goalId}/contributions")
    @Operation(summary = "Lister les contributions d'un objectif")
    public ResponseEntity<PageResponse<ContributionResponse>> list(
            @PathVariable UUID goalId,
            @Parameter(description = "Filtre par statut") @RequestParam(required = false) ContributionStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction) {
        return ResponseEntity.ok(contributionService.list(currentUserProvider.requireUserId(), goalId,
                status, page, size, sort, direction));
    }

    @GetMapping("/api/savings/contributions/{id}")
    @Operation(summary = "Consulter une contribution")
    @ApiResponse(responseCode = "404", description = "Contribution introuvable",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ContributionResponse> get(
            @PathVariable UUID id) {
        return ResponseEntity.ok(contributionService.get(currentUserProvider.requireUserId(), id));
    }

    @PutMapping("/api/savings/contributions/{id}")
    @Operation(summary = "Modifier une contribution en attente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contribution mise a jour"),
            @ApiResponse(responseCode = "409", description = "Contribution non modifiable")
    })
    public ResponseEntity<ContributionResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody ContributionUpdateRequest request) {
        return ResponseEntity.ok(contributionService.update(currentUserProvider.requireUserId(), id, request));
    }

    @PatchMapping("/api/savings/contributions/{id}/status")
    @Operation(summary = "Mettre a jour le statut d'une contribution en attente",
            description = "Une contribution PENDING peut devenir COMPLETED, FAILED ou CANCELLED. "
                    + "Une contribution COMPLETED alimente la progression de l'objectif.")
    public ResponseEntity<ContributionResponse> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ContributionStatusRequest request) {
        return ResponseEntity.ok(contributionService.updateStatus(
                currentUserProvider.requireUserId(), id, request));
    }

    @DeleteMapping("/api/savings/contributions/{id}")
    @Operation(summary = "Annuler une contribution en attente",
            description = "Suppression logique par passage au statut CANCELLED.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Contribution annulee"),
            @ApiResponse(responseCode = "404", description = "Contribution introuvable"),
            @ApiResponse(responseCode = "409", description = "Seules les contributions en attente sont annulables")
    })
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        contributionService.delete(currentUserProvider.requireUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/savings/admin/contributions")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lister toutes les contributions (ADMIN)",
            description = "Contributions de tous les objectifs et utilisateurs. Admin uniquement.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste paginee"),
            @ApiResponse(responseCode = "403", description = "L'appelant n'est pas ADMIN",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<PageResponse<ContributionResponse>> listAllContributions(
            @RequestParam(required = false) ContributionStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction) {
        return ResponseEntity.ok(contributionService.listAllContributions(status, page, size, sort, direction));
    }
}
