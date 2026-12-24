package tn.esprit.splitpay.recurring.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.splitpay.recurring.dto.RecurringRequest;
import tn.esprit.splitpay.recurring.dto.RecurringResponse;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.enums.SplitType;
import tn.esprit.splitpay.recurring.exception.ForbiddenOperationException;
import tn.esprit.splitpay.recurring.exception.InvalidInputException;
import tn.esprit.splitpay.recurring.exception.RecurringNotFoundException;
import tn.esprit.splitpay.recurring.mapper.RecurringMapper;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.repository.RecurringOccurrenceRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RecurringServiceTest {
    private RecurringExpenseRepository recurringExpenseRepository;
    private RecurringOccurrenceRepository occurrenceRepository;
    private RecurringService recurringService;

    @BeforeEach
    void setUp() {
        recurringExpenseRepository = mock(RecurringExpenseRepository.class);
        occurrenceRepository = mock(RecurringOccurrenceRepository.class);
        recurringService = new RecurringService(
                recurringExpenseRepository, occurrenceRepository, new RecurringMapper());
        when(recurringExpenseRepository.findAllByGroupIdAndTitleIgnoreCaseAndFrequencyAndActiveTrue(
                any(), any(), any())).thenReturn(List.of());
    }

    @Test
    void computesWeeklyAndMonthlyDueDates() {
        LocalDate date = LocalDate.of(2025, 1, 15);
        assertEquals(LocalDate.of(2025, 1, 22), recurringService.computeNextDueDate(date, Frequency.WEEKLY));
        assertEquals(LocalDate.of(2025, 2, 15), recurringService.computeNextDueDate(date, Frequency.MONTHLY));
    }

    @Test
    void computesMonthlyDueDateAtEndOfMonth() {
        assertEquals(LocalDate.of(2025, 2, 28),
                recurringService.computeNextDueDate(LocalDate.of(2025, 1, 31), Frequency.MONTHLY));
    }

    @Test
    void rejectsNegativeAmount() {
        RecurringRequest request = request(new BigDecimal("-1.00"), "Courses", LocalDate.now());
        assertThrows(InvalidInputException.class, () -> recurringService.validateRecurrence(request, UUID.randomUUID()));
    }

    @Test
    void rejectsBlankTitle() {
        RecurringRequest request = request(BigDecimal.ONE, "   ", LocalDate.now());
        assertThrows(InvalidInputException.class, () -> recurringService.validateRecurrence(request, UUID.randomUUID()));
    }

    @Test
    void rejectsPastDueDate() {
        RecurringRequest request = request(BigDecimal.ONE, "Courses", LocalDate.now().minusDays(1));
        assertThrows(InvalidInputException.class, () -> recurringService.validateRecurrence(request, UUID.randomUUID()));
    }

    @Test
    void deletesOccurrencesBeforeTheirRule() {
        RecurringExpense recurring = ownedRecurring();
        when(recurringExpenseRepository.findByIdForUpdate(recurring.getId())).thenReturn(Optional.of(recurring));

        recurringService.delete(recurring.getId(), recurring.getPayerId());

        var order = inOrder(occurrenceRepository, recurringExpenseRepository);
        order.verify(occurrenceRepository).deleteAllByRecurringExpenseId(recurring.getId());
        order.verify(recurringExpenseRepository).delete(recurring);
    }

    @Test
    void deletesNothingForNonOwner() {
        RecurringExpense recurring = ownedRecurring();
        when(recurringExpenseRepository.findByIdForUpdate(recurring.getId())).thenReturn(Optional.of(recurring));

        assertThrows(ForbiddenOperationException.class,
                () -> recurringService.delete(recurring.getId(), UUID.randomUUID()));

        verifyNoInteractions(occurrenceRepository);
        verify(recurringExpenseRepository, never()).delete(any());
    }

    @Test
    void deletesNothingForUnknownRule() {
        assertThrows(RecurringNotFoundException.class,
                () -> recurringService.delete(UUID.randomUUID(), UUID.randomUUID()));

        verifyNoInteractions(occurrenceRepository);
    }

    private RecurringExpense ownedRecurring() {
        RecurringExpense recurring = new RecurringExpense();
        recurring.setId(UUID.randomUUID());
        recurring.setPayerId(UUID.randomUUID());
        return recurring;
    }

    @Test
    void rejectsModificationByNonOwner() {
        UUID recurringId = UUID.randomUUID();
        RecurringExpense recurring = new RecurringExpense();
        recurring.setId(recurringId);
        recurring.setPayerId(UUID.randomUUID());
        when(recurringExpenseRepository.findById(recurringId)).thenReturn(Optional.of(recurring));

        assertThrows(ForbiddenOperationException.class,
                () -> recurringService.setActive(recurringId, false, UUID.randomUUID()));
    }

    @Test
    void allowsOwnerToReadRecurring() {
        UUID recurringId = UUID.randomUUID();
        UUID payerId = UUID.randomUUID();
        when(recurringExpenseRepository.findById(recurringId))
                .thenReturn(Optional.of(recurring(recurringId, payerId)));

        RecurringResponse response = recurringService.getById(recurringId, payerId);

        assertEquals(recurringId, response.id());
    }

    @Test
    void hidesRecurringFromNonOwner() {
        UUID recurringId = UUID.randomUUID();
        when(recurringExpenseRepository.findById(recurringId))
                .thenReturn(Optional.of(recurring(recurringId, UUID.randomUUID())));

        assertThrows(RecurringNotFoundException.class,
                () -> recurringService.getById(recurringId, UUID.randomUUID()));
    }

    @Test
    void adminManagesARuleOwnedBySomeoneElse() {
        UUID recurringId = UUID.randomUUID();
        RecurringExpense recurring = recurring(recurringId, UUID.randomUUID());
        when(recurringExpenseRepository.findById(recurringId)).thenReturn(Optional.of(recurring));
        when(recurringExpenseRepository.findByIdForUpdate(recurringId)).thenReturn(Optional.of(recurring));
        when(recurringExpenseRepository.save(recurring)).thenReturn(recurring);
        UUID payerId = recurring.getPayerId();

        RecurringResponse updated = recurringService.updateAsAdmin(
                recurringId, request(BigDecimal.TEN, "Loyer", LocalDate.now()));
        assertEquals("Loyer", updated.title());
        assertEquals(payerId, updated.payerId());
        assertEquals(false, recurringService.setActiveAsAdmin(recurringId, false).active());

        recurringService.deleteAsAdmin(recurringId);
        verify(occurrenceRepository).deleteAllByRecurringExpenseId(recurringId);
        verify(recurringExpenseRepository).delete(recurring);
    }

    @Test
    void validationStillAppliesToAdmins() {
        UUID recurringId = UUID.randomUUID();
        when(recurringExpenseRepository.findById(recurringId))
                .thenReturn(Optional.of(recurring(recurringId, UUID.randomUUID())));

        assertThrows(InvalidInputException.class, () -> recurringService.updateAsAdmin(
                recurringId, request(new BigDecimal("-1"), "Loyer", LocalDate.now())));
    }

    @Test
    void allowsDedicatedServiceRead() {
        UUID recurringId = UUID.randomUUID();
        when(recurringExpenseRepository.findById(recurringId))
                .thenReturn(Optional.of(recurring(recurringId, UUID.randomUUID())));

        assertEquals(recurringId, recurringService.getByIdForService(recurringId).id());
    }

    private RecurringExpense recurring(UUID id, UUID payerId) {
        RecurringExpense recurring = new RecurringExpense();
        recurring.setId(id);
        recurring.setGroupId(UUID.randomUUID());
        recurring.setPayerId(payerId);
        recurring.setTitle("Courses");
        recurring.setAmount(BigDecimal.ONE);
        recurring.setCurrency("TND");
        recurring.setSplitType(SplitType.EQUAL);
        recurring.setFrequency(Frequency.MONTHLY);
        recurring.setNextDueDate(LocalDate.now());
        recurring.setCreatedAt(Instant.now());
        return recurring;
    }

    private RecurringRequest request(BigDecimal amount, String title, LocalDate dueDate) {
        return new RecurringRequest(
                title, null, amount, "TND", SplitType.EQUAL, Frequency.MONTHLY, dueDate, UUID.randomUUID());
    }
}
