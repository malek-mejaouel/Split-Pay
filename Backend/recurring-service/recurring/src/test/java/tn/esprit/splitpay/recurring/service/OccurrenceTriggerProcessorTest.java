package tn.esprit.splitpay.recurring.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.splitpay.recurring.client.ExpenseCreatedResponse;
import tn.esprit.splitpay.recurring.client.ResilientExpenseGateway;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;
import tn.esprit.splitpay.recurring.enums.SplitType;
import tn.esprit.splitpay.recurring.exception.ConflictOperationException;
import tn.esprit.splitpay.recurring.exception.ForbiddenOperationException;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.repository.RecurringOccurrenceRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OccurrenceTriggerProcessorTest {
    private RecurringOccurrenceRepository occurrenceRepository;
    private RecurringExpenseRepository recurringRepository;
    private ResilientExpenseGateway expenseGateway;
    private OccurrenceTriggerProcessor processor;
    private RecurringOccurrence occurrence;
    private RecurringExpense recurring;
    private UUID payerId;

    @BeforeEach
    void setUp() {
        occurrenceRepository = mock(RecurringOccurrenceRepository.class);
        recurringRepository = mock(RecurringExpenseRepository.class);
        expenseGateway = mock(ResilientExpenseGateway.class);
        processor = new OccurrenceTriggerProcessor(occurrenceRepository, recurringRepository, expenseGateway);

        payerId = UUID.randomUUID();
        recurring = new RecurringExpense();
        recurring.setId(UUID.randomUUID());
        recurring.setPayerId(payerId);
        recurring.setGroupId(UUID.randomUUID());
        recurring.setAmount(new BigDecimal("25.00"));
        recurring.setSplitType(SplitType.EQUAL);
        recurring.setFrequency(Frequency.MONTHLY);
        recurring.setNextDueDate(LocalDate.of(2026, 12, 1));

        occurrence = new RecurringOccurrence();
        occurrence.setId(UUID.randomUUID());
        occurrence.setRecurringExpenseId(recurring.getId());
        occurrence.setScheduledDate(recurring.getNextDueDate());
        occurrence.setStatus(OccurrenceStatus.PLANNED);

        when(occurrenceRepository.findByIdForUpdate(occurrence.getId())).thenReturn(Optional.of(occurrence));
        when(recurringRepository.findById(recurring.getId())).thenReturn(Optional.of(recurring));
        when(occurrenceRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void recordsSuccessfulManualTrigger() {
        when(expenseGateway.createExpense(any(), any())).thenReturn(new ExpenseCreatedResponse("expense-1"));

        OccurrenceTriggerProcessor.TriggerResult result =
                processor.process(occurrence.getId(), payerId, "user-access-token");

        assertEquals(true, result.succeeded());
        assertEquals(OccurrenceStatus.CONFIRMED, occurrence.getStatus());
        assertEquals("expense-1", occurrence.getExpenseId());
        org.junit.jupiter.api.Assertions.assertNotNull(occurrence.getTriggeredAt());
        verify(occurrenceRepository).save(occurrence);
        verify(expenseGateway).createExpense(any(), eq("user-access-token"));
    }

    @Test
    void recordsFailedTriggerSoItCanBeRetriedManually() {
        when(expenseGateway.createExpense(any(), any())).thenThrow(new IllegalStateException("timeout"));

        OccurrenceTriggerProcessor.TriggerResult result =
                processor.process(occurrence.getId(), payerId, "user-access-token");

        assertEquals(false, result.succeeded());
        assertEquals(OccurrenceStatus.FAILED, occurrence.getStatus());
        verify(occurrenceRepository).save(occurrence);
    }

    @Test
    void refusesTriggerByAnotherMember() {
        assertThrows(ForbiddenOperationException.class,
                () -> processor.process(occurrence.getId(), UUID.randomUUID(), "user-access-token"));
    }

    @Test
    void preventsTriggeringAnOccurrenceTwice() {
        occurrence.setStatus(OccurrenceStatus.CREATED);

        assertThrows(ConflictOperationException.class,
                () -> processor.process(occurrence.getId(), payerId, "user-access-token"));
        org.mockito.Mockito.verifyNoInteractions(expenseGateway);
    }
}
