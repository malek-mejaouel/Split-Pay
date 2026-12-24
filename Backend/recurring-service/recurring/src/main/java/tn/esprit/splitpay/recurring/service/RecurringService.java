package tn.esprit.splitpay.recurring.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.recurring.dto.RecurringRequest;
import tn.esprit.splitpay.recurring.dto.RecurringResponse;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.exception.DuplicateRecurringException;
import tn.esprit.splitpay.recurring.exception.ForbiddenOperationException;
import tn.esprit.splitpay.recurring.exception.InvalidInputException;
import tn.esprit.splitpay.recurring.exception.RecurringNotFoundException;
import tn.esprit.splitpay.recurring.mapper.RecurringMapper;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.repository.RecurringOccurrenceRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class RecurringService {
    private final RecurringExpenseRepository recurringExpenseRepository;
    private final RecurringOccurrenceRepository occurrenceRepository;
    private final RecurringMapper recurringMapper;

    public RecurringService(
            RecurringExpenseRepository recurringExpenseRepository,
            RecurringOccurrenceRepository occurrenceRepository,
            RecurringMapper recurringMapper) {
        this.recurringExpenseRepository = recurringExpenseRepository;
        this.occurrenceRepository = occurrenceRepository;
        this.recurringMapper = recurringMapper;
    }

    public LocalDate computeNextDueDate(LocalDate current, Frequency frequency) {
        return switch (frequency) {
            case WEEKLY -> current.plusWeeks(1);
            case MONTHLY -> current.plusMonths(1);
        };
    }

    public void validateRecurrence(RecurringRequest request, UUID userId) {
        validateRecurrenceInput(request, null);
    }

    @Transactional
    public RecurringResponse create(RecurringRequest request, UUID userId) {
        validateRecurrenceInput(request, null);
        RecurringExpense recurring = recurringMapper.toEntity(request);
        recurring.setPayerId(userId);
        recurring.setCreatedAt(Instant.now());
        return recurringMapper.toResponse(recurringExpenseRepository.save(recurring));
    }

    @Transactional(readOnly = true)
    public Page<RecurringResponse> getAll(UUID groupId, Pageable pageable) {
        return recurringExpenseRepository.findByGroupId(groupId, pageable).map(recurringMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public RecurringResponse getById(UUID id, UUID userId) {
        RecurringExpense recurring = findRecurring(id);
        if (!recurring.getPayerId().equals(userId)) {
            throw new RecurringNotFoundException();
        }
        return recurringMapper.toResponse(recurring);
    }

    @Transactional(readOnly = true)
    public RecurringResponse getByIdForService(UUID id) {
        return recurringMapper.toResponse(findRecurring(id));
    }

    @Transactional
    public RecurringResponse update(UUID id, RecurringRequest request, UUID userId) {
        RecurringExpense recurring = findRecurring(id);
        ensureOwner(recurring, userId);
        return applyUpdate(recurring, request);
    }

    private RecurringResponse applyUpdate(RecurringExpense recurring, RecurringRequest request) {
        validateRecurrenceInput(request, recurring.getId());
        recurringMapper.updateEntity(recurring, request);
        return recurringMapper.toResponse(recurringExpenseRepository.save(recurring));
    }

    @Transactional
    public RecurringResponse setActive(UUID id, boolean active, UUID userId) {
        RecurringExpense recurring = findRecurring(id);
        ensureOwner(recurring, userId);
        return applyActive(recurring, active);
    }

    private RecurringResponse applyActive(RecurringExpense recurring, boolean active) {
        recurring.setActive(active);
        return recurringMapper.toResponse(recurringExpenseRepository.save(recurring));
    }

    /**
     * Supprime la règle et toutes ses échéances, inaccessibles sans elle. Les dépenses déjà créées
     * dans l'expense-service ne sont pas touchées.
     */
    @Transactional
    public void delete(UUID id, UUID userId) {
        RecurringExpense recurring = findRecurringForUpdate(id);
        ensureOwner(recurring, userId);
        deleteWithOccurrences(recurring);
    }

    private void deleteWithOccurrences(RecurringExpense recurring) {
        occurrenceRepository.deleteAllByRecurringExpenseId(recurring.getId());
        recurringExpenseRepository.delete(recurring);
    }

    // Administration : pas de contrôle du payeur, /api/recurring/admin/** étant réservé à ROLE_ADMIN
    // par SecurityConfig. Les règles de validation restent les mêmes.

    @Transactional(readOnly = true)
    public Page<RecurringResponse> getAllAsAdmin(Pageable pageable) {
        return recurringExpenseRepository.findAll(pageable).map(recurringMapper::toResponse);
    }

    @Transactional
    public RecurringResponse updateAsAdmin(UUID id, RecurringRequest request) {
        return applyUpdate(findRecurring(id), request);
    }

    @Transactional
    public RecurringResponse setActiveAsAdmin(UUID id, boolean active) {
        return applyActive(findRecurring(id), active);
    }

    @Transactional
    public void deleteAsAdmin(UUID id) {
        deleteWithOccurrences(findRecurringForUpdate(id));
    }

    private void validateRecurrenceInput(RecurringRequest request, UUID excludedId) {
        if (request == null) {
            throw new InvalidInputException("La récurrence est obligatoire");
        }
        BigDecimal amount = request.amount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidInputException("Le montant doit être supérieur à zéro");
        }
        if (amount.scale() > 2) {
            throw new InvalidInputException("Le montant ne peut pas comporter plus de deux décimales");
        }
        if (request.nextDueDate() == null || request.nextDueDate().isBefore(LocalDate.now())) {
            throw new InvalidInputException("La prochaine échéance doit être aujourd'hui ou dans le futur");
        }
        String title = request.title() == null ? "" : request.title().trim();
        if (title.length() < 3 || title.length() > 100 || !title.matches("(?s).*([\\p{L}\\p{N}]).*")) {
            throw new InvalidInputException("Le titre doit contenir entre 3 et 100 caractères et au moins une lettre ou un chiffre");
        }
        if (request.groupId() == null || request.frequency() == null || request.splitType() == null) {
            throw new InvalidInputException("Le groupe, la fréquence et le type de partage sont obligatoires");
        }
        boolean duplicate = recurringExpenseRepository
                .findAllByGroupIdAndTitleIgnoreCaseAndFrequencyAndActiveTrue(
                        request.groupId(), title, request.frequency())
                .stream()
                .anyMatch(existing -> !existing.getId().equals(excludedId));
        if (duplicate) {
            throw new DuplicateRecurringException();
        }
    }

    private RecurringExpense findRecurring(UUID id) {
        return recurringExpenseRepository.findById(id).orElseThrow(RecurringNotFoundException::new);
    }

    private RecurringExpense findRecurringForUpdate(UUID id) {
        return recurringExpenseRepository.findByIdForUpdate(id).orElseThrow(RecurringNotFoundException::new);
    }

    private void ensureOwner(RecurringExpense recurring, UUID userId) {
        if (!recurring.getPayerId().equals(userId)) {
            throw new ForbiddenOperationException();
        }
    }
}
