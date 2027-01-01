package tn.esprit.splitpay.recurring.service;

import org.junit.jupiter.api.Test;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;
import tn.esprit.splitpay.recurring.mapper.RecurringMapper;
import tn.esprit.splitpay.recurring.messaging.RecurringEventPublisher;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.repository.RecurringOccurrenceRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecurringOccurrenceServiceTest {
    @Test
    void doesNotPublishAnOccurrenceMoreThanOnce() {
        RecurringOccurrenceRepository occurrenceRepository = mock(RecurringOccurrenceRepository.class);
        RecurringExpenseRepository recurringRepository = mock(RecurringExpenseRepository.class);
        RecurringEventPublisher eventPublisher = mock(RecurringEventPublisher.class);
        RecurringExpense recurring = recurring();
        RecurringOccurrenceService service = service(
                occurrenceRepository, recurringRepository, eventPublisher);
        RecurringOccurrence[] savedOccurrence = new RecurringOccurrence[1];

        when(recurringRepository.findByIdForUpdate(recurring.getId())).thenReturn(Optional.of(recurring));
        when(occurrenceRepository.findByRecurringExpenseIdAndScheduledDate(
                recurring.getId(), recurring.getNextDueDate()))
                .thenAnswer(invocation -> Optional.ofNullable(savedOccurrence[0]));
        when(occurrenceRepository.save(any())).thenAnswer(invocation -> {
            savedOccurrence[0] = invocation.getArgument(0);
            return savedOccurrence[0];
        });

        service.publishDueOccurrence(recurring.getId(), 3);
        service.publishDueOccurrence(recurring.getId(), 3);

        verify(eventPublisher, times(1)).publishOccurrenceReady(recurring, savedOccurrence[0]);
    }

    @Test
    void leavesNotificationTimestampEmptyWhenPublishingFails() {
        RecurringOccurrenceRepository occurrenceRepository = mock(RecurringOccurrenceRepository.class);
        RecurringExpenseRepository recurringRepository = mock(RecurringExpenseRepository.class);
        RecurringEventPublisher eventPublisher = mock(RecurringEventPublisher.class);
        RecurringExpense recurring = recurring();
        RecurringOccurrence occurrence = new RecurringOccurrence();
        occurrence.setId(UUID.randomUUID());
        occurrence.setRecurringExpenseId(recurring.getId());
        occurrence.setScheduledDate(recurring.getNextDueDate());
        when(recurringRepository.findByIdForUpdate(recurring.getId())).thenReturn(Optional.of(recurring));
        when(occurrenceRepository.findByRecurringExpenseIdAndScheduledDate(
                recurring.getId(), recurring.getNextDueDate())).thenReturn(Optional.of(occurrence));
        org.mockito.Mockito.doThrow(new IllegalStateException("broker unavailable"))
                .when(eventPublisher).publishOccurrenceReady(recurring, occurrence);

        service(occurrenceRepository, recurringRepository, eventPublisher)
                .publishDueOccurrence(recurring.getId(), 3);

        org.junit.jupiter.api.Assertions.assertNull(occurrence.getNotifiedAt());
        verify(occurrenceRepository, never()).save(occurrence);
    }

    @Test
    void completesExpenseEventOnlyOnceAndAdvancesMonthlyDateOnce() {
        RecurringOccurrenceRepository occurrenceRepository = mock(RecurringOccurrenceRepository.class);
        RecurringExpenseRepository recurringRepository = mock(RecurringExpenseRepository.class);
        RecurringExpense recurring = recurring();
        recurring.setNextDueDate(LocalDate.of(2025, 1, 31));
        recurring.setFrequency(Frequency.MONTHLY);
        RecurringOccurrence occurrence = new RecurringOccurrence();
        occurrence.setId(UUID.randomUUID());
        occurrence.setRecurringExpenseId(recurring.getId());
        occurrence.setScheduledDate(recurring.getNextDueDate());
        occurrence.setStatus(OccurrenceStatus.CONFIRMED);
        when(recurringRepository.findByIdForUpdate(recurring.getId())).thenReturn(Optional.of(recurring));
        when(occurrenceRepository.findByIdForUpdate(occurrence.getId())).thenReturn(Optional.of(occurrence));

        RecurringOccurrenceService service = service(
                occurrenceRepository, recurringRepository, mock(RecurringEventPublisher.class));
        service.completeFromExpense(occurrence.getId(), recurring.getId(), "expense-1", recurring.getGroupId());
        service.completeFromExpense(occurrence.getId(), recurring.getId(), "expense-1", recurring.getGroupId());

        org.junit.jupiter.api.Assertions.assertEquals(OccurrenceStatus.CREATED, occurrence.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("expense-1", occurrence.getExpenseId());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(2025, 2, 28), recurring.getNextDueDate());
        verify(recurringRepository, times(1)).save(recurring);
    }

    @Test
    void ignoresAnExpenseOfAnotherGroup() {
        RecurringOccurrenceRepository occurrenceRepository = mock(RecurringOccurrenceRepository.class);
        RecurringExpenseRepository recurringRepository = mock(RecurringExpenseRepository.class);
        RecurringExpense recurring = recurring();
        when(recurringRepository.findByIdForUpdate(recurring.getId())).thenReturn(Optional.of(recurring));

        service(occurrenceRepository, recurringRepository, mock(RecurringEventPublisher.class))
                .completeFromExpense(UUID.randomUUID(), recurring.getId(), "expense-1", UUID.randomUUID());

        org.mockito.Mockito.verifyNoInteractions(occurrenceRepository);
        verify(recurringRepository, never()).save(any());
    }

    private RecurringExpense recurring() {
        RecurringExpense recurring = new RecurringExpense();
        recurring.setId(UUID.randomUUID());
        recurring.setGroupId(UUID.randomUUID());
        recurring.setPayerId(UUID.randomUUID());
        recurring.setTitle("Courses");
        recurring.setAmount(java.math.BigDecimal.TEN);
        recurring.setCurrency("TND");
        recurring.setFrequency(Frequency.MONTHLY);
        recurring.setNextDueDate(LocalDate.now());
        recurring.setActive(true);
        recurring.setCreatedAt(Instant.now());
        return recurring;
    }

    private RecurringOccurrenceService service(
            RecurringOccurrenceRepository occurrenceRepository,
            RecurringExpenseRepository recurringRepository,
            RecurringEventPublisher eventPublisher) {
        RecurringService recurringService = new RecurringService(
                recurringRepository, occurrenceRepository, new RecurringMapper());
        return new RecurringOccurrenceService(
                occurrenceRepository, recurringRepository, new RecurringMapper(),
                eventPublisher, recurringService, mock(OccurrenceTriggerProcessor.class), 3);
    }
}
