package com.splitpay.budget.controller;

import com.splitpay.budget.dto.AvailabilityResponse;
import com.splitpay.budget.dto.BudgetResponse;
import com.splitpay.budget.dto.CategoryRequest;
import com.splitpay.budget.dto.CategoryResponse;
import com.splitpay.budget.dto.CreateBudgetRequest;
import com.splitpay.budget.dto.UpdateBudgetRequest;
import com.splitpay.budget.dto.UpdateStatusRequest;
import com.splitpay.budget.entity.BudgetStatus;
import com.splitpay.budget.security.CurrentUserProvider;
import com.splitpay.budget.service.BudgetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

/**
 * API des budgets de groupe. L'identifiant de l'utilisateur vient toujours du JWT,
 * jamais du corps de la requete ; chaque appel exige l'appartenance au groupe.
 */
@RestController
@RequestMapping(value = "/api/budgets", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Budgets", description = "Budgets de groupe, categories et plafonds")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class BudgetController {

    private final BudgetService budgetService;
    private final CurrentUserProvider currentUser;

    /* ===================== Budgets ===================== */

    @PostMapping
    @Operation(summary = "Creer un budget pour un groupe (avec categories initiales optionnelles)")
    public ResponseEntity<BudgetResponse> create(@Valid @RequestBody CreateBudgetRequest request) {
        BudgetResponse created = budgetService.create(request, currentUser.requireUserId());
        return ResponseEntity.created(URI.create("/api/budgets/" + created.id())).body(created);
    }

    @GetMapping
    @Operation(summary = "Lister les budgets d'un groupe", description = "Filtre optionnel par statut.")
    public List<BudgetResponse> list(@RequestParam UUID groupId,
                                     @RequestParam(required = false) BudgetStatus status) {
        return budgetService.list(groupId, status, currentUser.requireUserId());
    }

    @GetMapping("/{budgetId}")
    @Operation(summary = "Consulter un budget avec ses categories, cumuls depenses et ecarts")
    public BudgetResponse get(@PathVariable UUID budgetId) {
        return budgetService.get(budgetId, currentUser.requireUserId());
    }

    @PutMapping("/{budgetId}")
    @Operation(summary = "Modifier un budget ACTIVE (nom, total, periode, seuil d'alerte)")
    public BudgetResponse update(@PathVariable UUID budgetId, @Valid @RequestBody UpdateBudgetRequest request) {
        return budgetService.update(budgetId, request, currentUser.requireUserId());
    }

    @PatchMapping("/{budgetId}/status")
    @Operation(summary = "Changer le statut d'un budget (ACTIVE, CLOSED, CANCELLED)")
    public BudgetResponse updateStatus(@PathVariable UUID budgetId, @Valid @RequestBody UpdateStatusRequest request) {
        return budgetService.updateStatus(budgetId, request.status(), currentUser.requireUserId());
    }

    @DeleteMapping("/{budgetId}")
    @Operation(summary = "Supprimer un budget et ses categories")
    public ResponseEntity<Void> delete(@PathVariable UUID budgetId) {
        budgetService.delete(budgetId, currentUser.requireUserId());
        return ResponseEntity.noContent().build();
    }

    /* ===================== Categories ===================== */

    @GetMapping("/{budgetId}/categories")
    @Operation(summary = "Depenses par categorie comparees aux plafonds",
            description = "Triees par taux de consommation decroissant.")
    public List<CategoryResponse> categories(@PathVariable UUID budgetId) {
        return budgetService.listCategories(budgetId, currentUser.requireUserId());
    }

    @PostMapping("/{budgetId}/categories")
    @Operation(summary = "Ajouter une categorie budgetaire")
    public ResponseEntity<CategoryResponse> addCategory(@PathVariable UUID budgetId,
                                                        @Valid @RequestBody CategoryRequest request) {
        CategoryResponse created = budgetService.addCategory(budgetId, request, currentUser.requireUserId());
        return ResponseEntity.created(URI.create("/api/budgets/" + budgetId + "/categories/" + created.id()))
                .body(created);
    }

    @PutMapping("/{budgetId}/categories/{categoryId}")
    @Operation(summary = "Modifier une categorie (nom, plafond, description)")
    public CategoryResponse updateCategory(@PathVariable UUID budgetId, @PathVariable UUID categoryId,
                                           @Valid @RequestBody CategoryRequest request) {
        return budgetService.updateCategory(budgetId, categoryId, request, currentUser.requireUserId());
    }

    @DeleteMapping("/{budgetId}/categories/{categoryId}")
    @Operation(summary = "Supprimer une categorie")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID budgetId, @PathVariable UUID categoryId) {
        budgetService.deleteCategory(budgetId, categoryId, currentUser.requireUserId());
        return ResponseEntity.noContent().build();
    }

    /* ===================== Appel synchrone entrant (expense-service) ===================== */

    @GetMapping("/availability")
    @Operation(summary = "Montant disponible d'une categorie (appele par expense-service avant de valider une depense)",
            description = "budgetDefined=false si le groupe n'a pas de budget actif ou si la categorie n'existe pas : "
                    + "ce n'est pas une erreur.")
    public AvailabilityResponse availability(
            @RequestParam UUID groupId,
            @RequestParam String category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) BigDecimal amount) {
        return budgetService.availability(groupId, category, date, amount, currentUser.requireUserId());
    }
}
