package tn.esprit.splitpay.recurring.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.recurring.client.ExpenseClientException;
import tn.esprit.splitpay.recurring.client.ExpenseCreatedResponse;
import tn.esprit.splitpay.recurring.client.ExpenseRequest;
import tn.esprit.splitpay.recurring.client.ResilientExpenseGateway;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;
import tn.esprit.splitpay.recurring.exception.ConflictOperationException;
import tn.esprit.splitpay.recurring.exception.ForbiddenOperationException;
import tn.esprit.splitpay.recurring.exception.RecurringNotFoundException;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.repository.RecurringOccurrenceRepository;

import java.time.Instant;
import java.util.UUID;

@Service
public class OccurrenceTriggerProcessor {
    private final RecurringOccurrenceRepository occurrenceRepository;
    private final RecurringExpenseRepository recurringExpenseRepository;
    private final ResilientExpenseGateway expenseGateway;

    public OccurrenceTriggerProcessor(
            RecurringOccurrenceRepository occurrenceRepository,
            RecurringExpenseRepository recurringExpenseRepository,
            ResilientExpenseGateway expenseGateway) {
        this.occurrenceRepository = occurrenceRepository;
        this.recurringExpenseRepository = recurringExpenseRepository;
        this.expenseGateway = expenseGateway;
    }

    @Transactional
    public TriggerResult process(UUID occurrenceId, UUID payerId, String jwtToken) {
        RecurringOccurrence occurrence = occurrenceRepository
                .findByIdForUpdate(occurrenceId)
                .orElseThrow(RecurringNotFoundException::new);
        RecurringExpense recurring = recurringExpenseRepository.findById(occurrence.getRecurringExpenseId())
                .orElseThrow(RecurringNotFoundException::new);
        if (!recurring.getPayerId().equals(payerId)) {
            throw new ForbiddenOperationException();
        }
        if (occurrence.getStatus() != OccurrenceStatus.PLANNED
                && occurrence.getStatus() != OccurrenceStatus.CONFIRMED
                && occurrence.getStatus() != OccurrenceStatus.FAILED) {
            throw new ConflictOperationException(
                    "Seules les occurrences PLANNED, CONFIRMED ou FAILED peuvent être déclenchées");
        }
        java.math.BigDecimal amount =
                occurrence.getAmount() != null ? occurrence.getAmount() : recurring.getAmount();
        ExpenseCreatedResponse response;
        try {
            response = expenseGateway.createExpense(new ExpenseRequest(
                    recurring.getGroupId(),
                    recurring.getPayerId(),
                    amount,
                    recurring.getSplitType(),
                    recurring.getId(),
                    occurrence.getId()
            ), jwtToken);
            if (response == null || response.expenseId() == null || response.expenseId().isBlank()) {
                throw new IllegalStateException("Le service des dépenses a renvoyé un identifiant vide");
            }
        } catch (RuntimeException exception) {
            occurrence.setStatus(OccurrenceStatus.FAILED);
            occurrenceRepository.save(occurrence);
            return TriggerResult.failure(exception);
        }
        occurrence.setStatus(OccurrenceStatus.CONFIRMED);
        occurrence.setExpenseId(response.expenseId());
        occurrence.setTriggeredAt(Instant.now());
        occurrenceRepository.save(occurrence);
        return TriggerResult.success(response.expenseId());
    }

    public record TriggerResult(String expenseId, RuntimeException failure) {
        public static TriggerResult success(String expenseId) {
            return new TriggerResult(expenseId, null);
        }

        public static TriggerResult failure(RuntimeException failure) {
            return new TriggerResult(null, failure);
        }

        public boolean succeeded() {
            return failure == null;
        }

        public RuntimeException asException() {
            return new ExpenseClientException("La création de la dépense a échoué ; vous pouvez réessayer manuellement", failure);
        }
    }
}
