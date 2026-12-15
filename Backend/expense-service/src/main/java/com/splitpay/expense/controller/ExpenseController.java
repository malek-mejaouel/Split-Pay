package com.splitpay.expense.controller;

import com.splitpay.expense.domain.ExpenseStatus;
import com.splitpay.expense.dto.ExpenseRequest;
import com.splitpay.expense.dto.ExpenseResponse;
import com.splitpay.expense.dto.ShareRequest;
import com.splitpay.expense.dto.ShareResponse;
import com.splitpay.expense.dto.SplitRequest;
import com.splitpay.expense.dto.SplitTypeRequest;
import com.splitpay.expense.service.ExpenseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/expenses")
@Tag(name = "Expenses", description = "Depenses communes et repartition des montants")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    // ---------------------------------------------------------------- depenses

    @PostMapping
    @Operation(summary = "Creer une depense (appelable par Recurring Service)")
    public ResponseEntity<ExpenseResponse> create(@Valid @RequestBody ExpenseRequest request) {
        ExpenseResponse created = expenseService.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @GetMapping
    @Operation(summary = "Historique des depenses d'un groupe (filtres : category, status, from, to)")
    public List<ExpenseResponse> search(@RequestParam UUID groupId,
                                        @RequestParam(required = false) String category,
                                        @RequestParam(required = false) ExpenseStatus status,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return expenseService.search(groupId, category, status, from, to);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une depense avec ses parts (appele par Settlement Service)")
    public ExpenseResponse get(@PathVariable Long id) {
        return expenseService.findById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une depense non confirmee")
    public ExpenseResponse update(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
        return expenseService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une depense non confirmee")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        expenseService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- repartition

    @PutMapping("/{id}/split-type")
    @Operation(summary = "Modifier la methode de repartition (supprime les parts existantes)")
    public ExpenseResponse changeSplitType(@PathVariable Long id, @Valid @RequestBody SplitTypeRequest request) {
        return expenseService.changeSplitType(id, request.splitType());
    }

    @PostMapping("/{id}/split")
    @Operation(summary = "Generer les parts avec la strategie de la depense (action explicite)")
    public ExpenseResponse generateSplit(@PathVariable Long id, @Valid @RequestBody SplitRequest request) {
        return expenseService.generateSplit(id, request);
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Valider la repartition : publie l'evenement ExpenseSplitConfirmed")
    public ExpenseResponse confirm(@PathVariable Long id) {
        return expenseService.confirm(id);
    }

    // ---------------------------------------------------------------- parts individuelles

    @GetMapping("/{id}/shares")
    @Operation(summary = "Lister les parts d'une depense")
    public List<ShareResponse> getShares(@PathVariable Long id) {
        return expenseService.getShares(id);
    }

    @PostMapping("/{id}/shares")
    @Operation(summary = "Ajouter un membre concerne avec sa part")
    public ResponseEntity<ShareResponse> addShare(@PathVariable Long id, @Valid @RequestBody ShareRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.addShare(id, request));
    }

    @PutMapping("/{id}/shares/{shareId}")
    @Operation(summary = "Modifier la part d'un membre")
    public ShareResponse updateShare(@PathVariable Long id, @PathVariable Long shareId,
                                     @Valid @RequestBody ShareRequest request) {
        return expenseService.updateShare(id, shareId, request);
    }

    @DeleteMapping("/{id}/shares/{shareId}")
    @Operation(summary = "Retirer un membre de la depense")
    public ResponseEntity<Void> deleteShare(@PathVariable Long id, @PathVariable Long shareId) {
        expenseService.deleteShare(id, shareId);
        return ResponseEntity.noContent().build();
    }
}
