package tn.esprit.splitpay.recurring.scheduler;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecurringSchedulerTest {
    @Test
    void publishesOccurrencesForDueRulesWithoutCallingExpenseService() {
        RecurringExpenseRepository recurringRepository = mock(RecurringExpenseRepository.class);
        RecurringOccurrenceService occurrenceService = mock(RecurringOccurrenceService.class);
        RecurringExpense recurring = new RecurringExpense();
        UUID recurringId = UUID.randomUUID();
        recurring.setId(recurringId);
        when(recurringRepository.findByActiveTrueAndNextDueDateLessThanEqual(
                org.mockito.ArgumentMatchers.any(LocalDate.class),
                org.mockito.ArgumentMatchers.any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(recurring)));

        new RecurringScheduler(recurringRepository, occurrenceService, 3).publishUpcomingOccurrences();

        verify(occurrenceService).publishDueOccurrence(recurringId, 3);
    }
}
