package tn.esprit.splitpay.recurring.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.recurring.dto.OccurrenceRequest;
import tn.esprit.splitpay.recurring.dto.RecurringOccurrenceResponse;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;
import tn.esprit.splitpay.recurring.exception.ConflictOperationException;
import tn.esprit.splitpay.recurring.exception.ForbiddenOperationException;
import tn.esprit.splitpay.recurring.exception.RecurringNotFoundException;
import tn.esprit.splitpay.recurring.mapper.RecurringMapper;
import tn.esprit.splitpay.recurring.messaging.RecurringEventPublisher;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.repository.RecurringOccurrenceRepository;
import tn.esprit.splitpay.recurring.service.OccurrenceTriggerProcessor.TriggerResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class RecurringOccurrenceService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RecurringOccurrenceService.class);
    private static final List<OccurrenceStatus> INCOMPLETE_TRIGGER_STATUSES =
            List.of(OccurrenceStatus.CONFIRMED, OccurrenceStatus.FAILED);

    private final RecurringOccurrenceRepository occurrenceRepository;
    private final RecurringExpenseRepository recurringExpenseRepository;
    private final RecurringMapper recurringMapper;
    private final RecurringEventPublisher eventPublisher;
    private final RecurringService recurringService;
    private final OccurrenceTriggerProcessor triggerProcessor;
    private final int advanceDays;

    public RecurringOccurrenceService(
            RecurringOccurrenceRepository occurrenceRepository,
            RecurringExpenseRepository recurringExpenseRepository,
            RecurringMapper recurringMapper,
            RecurringEventPublisher eventPublisher,
            RecurringService recurringService,
            OccurrenceTriggerProcessor triggerProcessor,
            @Value("${recurring.scheduler.advance-days:3}") int advanceDays) {
        this.occurrenceRepository = occurrenceRepository;
        this.recurringExpenseRepository = recurringExpenseRepository;
        this.recurringMapper = recurringMapper;
        this.eventPublisher = eventPublisher;
        this.recurringService = recurringService;
        this.triggerProcessor = triggerProcessor;
        this.advanceDays = advanceDays;
    }

    @Transactional
    public void publishDueOccurrence(UUID recurringExpenseId, int advanceDays) {
        RecurringExpense recurring = recurringExpenseRepository.findByIdForUpdate(recurringExpenseId)
                .orElseThrow(RecurringNotFoundException::new);
        if (!recurring.isActive()
                || recurring.getNextDueDate().isAfter(LocalDate.now().plusDays(advanceDays))) {
            return;
        }

        RecurringOccurrence occurrence = occurrenceRepository
                .findByRecurringExpenseIdAndScheduledDate(recurringExpenseId, recurring.getNextDueDate())
                .orElseGet(() -> {
                    RecurringOccurrence newOccurrence = new RecurringOccurrence();
                    newOccurrence.setRecurringExpenseId(recurringExpenseId);
                    newOccurrence.setScheduledDate(recurring.getNextDueDate());
                    newOccurrence.setAmount(recurring.getAmount());
                    newOccurrence.setStatus(OccurrenceStatus.PLANNED);
                    return occurrenceRepository.save(newOccurrence);
                });
        if (occurrence.getStatus() == OccurrenceStatus.CREATED || occurrence.getNotifiedAt() != null) {
            return;
        }
        publishOccurrenceReady(recurring, occurrence);
    }

    @Transactional(readOnly = true)
    public Page<RecurringOccurrenceResponse> getAll(UUID payerId, OccurrenceStatus status, Pageable pageable) {
        return occurrenceRepository.findAllByPayerIdAndOptionalStatus(payerId, status, pageable)
                .map(recurringMapper::toOccurrenceResponse);
    }

    @Transactional(readOnly = true)
    public Page<RecurringOccurrenceResponse> listByRule(UUID recurringExpenseId, UUID payerId, Pageable pageable) {
        findOwnedRecurring(recurringExpenseId, payerId);
        return pageOfRule(recurringExpenseId, pageable);
    }

    /** Administration : pas de contrôle du payeur (route réservée à ROLE_ADMIN). */
    @Transactional(readOnly = true)
    public Page<RecurringOccurrenceResponse> listByRuleAsAdmin(UUID recurringExpenseId, Pageable pageable) {
        if (!recurringExpenseRepository.existsById(recurringExpenseId)) {
            throw new RecurringNotFoundException();
        }
        return pageOfRule(recurringExpenseId, pageable);
    }

    private Page<RecurringOccurrenceResponse> pageOfRule(UUID recurringExpenseId, Pageable pageable) {
        return occurrenceRepository
                .findAllByRecurringExpenseIdOrderByScheduledDateAsc(recurringExpenseId, pageable)
                .map(recurringMapper::toOccurrenceResponse);
    }

    @Transactional(readOnly = true)
    public RecurringOccurrenceResponse getById(UUID id, UUID payerId) {
        return occurrenceRepository.findByIdAndPayerId(id, payerId)
                .map(recurringMapper::toOccurrenceResponse)
                .orElseThrow(RecurringNotFoundException::new);
    }

    @Transactional
    public RecurringOccurrenceResponse createOccurrence(
            UUID recurringExpenseId, OccurrenceRequest request, UUID payerId) {
        RecurringExpense recurring = findOwnedRecurring(recurringExpenseId, payerId);
        ensureNoDuplicate(recurringExpenseId, request.scheduledDate(), null);

        RecurringOccurrence occurrence = recurringMapper.toOccurrenceEntity(request);
        occurrence.setRecurringExpenseId(recurringExpenseId);
        occurrence.setStatus(OccurrenceStatus.PLANNED);
        RecurringOccurrence saved = occurrenceRepository.save(occurrence);

        if (!saved.getScheduledDate().isAfter(LocalDate.now().plusDays(advanceDays))) {
            publishOccurrenceReady(recurring, saved);
        }
        return recurringMapper.toOccurrenceResponse(saved);
    }

    @Transactional
    public RecurringOccurrenceResponse updateOccurrence(
            UUID id, OccurrenceRequest request, UUID payerId) {
        RecurringOccurrence occurrence = findOwnedOccurrenceForUpdate(id, payerId);
        if (occurrence.getStatus() != OccurrenceStatus.PLANNED) {
            throw new ConflictOperationException(
                    "Seule une occurrence PLANNED peut être modifiée (statut actuel : "
                            + occurrence.getStatus() + ")");
        }
        ensureNoDuplicate(occurrence.getRecurringExpenseId(), request.scheduledDate(), id);

        recurringMapper.updateOccurrenceEntity(occurrence, request);
        return recurringMapper.toOccurrenceResponse(occurrenceRepository.save(occurrence));
    }

    @Transactional
    public RecurringOccurrenceResponse cancelOccurrence(UUID id, UUID payerId) {
        return applyCancel(findOwnedOccurrenceForUpdate(id, payerId));
    }

    /** Administration : pas de contrôle du payeur (route réservée à ROLE_ADMIN). */
    @Transactional
    public RecurringOccurrenceResponse cancelOccurrenceAsAdmin(UUID id) {
        return applyCancel(occurrenceRepository.findByIdForUpdate(id).orElseThrow(RecurringNotFoundException::new));
    }

    private RecurringOccurrenceResponse applyCancel(RecurringOccurrence occurrence) {
        if (occurrence.getStatus() == OccurrenceStatus.CREATED) {
            throw new ConflictOperationException("Une occurrence CREATED ne peut pas être annulée");
        }
        occurrence.setStatus(OccurrenceStatus.CANCELLED);
        return recurringMapper.toOccurrenceResponse(occurrenceRepository.save(occurrence));
    }

    @Transactional
    public RecurringOccurrenceResponse notifyOccurrence(UUID id, UUID payerId) {
        RecurringOccurrence occurrence = findOwnedOccurrenceForUpdate(id, payerId);
        if (occurrence.getStatus() == OccurrenceStatus.CREATED
                || occurrence.getStatus() == OccurrenceStatus.CANCELLED) {
            throw new ConflictOperationException(
                    "Une occurrence " + occurrence.getStatus() + " ne peut pas être notifiée");
        }
        RecurringExpense recurring = recurringExpenseRepository
                .findById(occurrence.getRecurringExpenseId())
                .orElseThrow(RecurringNotFoundException::new);
        publishOccurrenceReady(recurring, occurrence);
        return recurringMapper.toOccurrenceResponse(occurrence);
    }

    public RecurringOccurrenceResponse trigger(UUID id, UUID payerId, String jwtToken, boolean paidFromWallet) {
        TriggerResult result = triggerProcessor.process(id, payerId, jwtToken, paidFromWallet);
        if (!result.succeeded()) {
            throw result.asException();
        }
        return getById(id, payerId);
    }

    @Transactional
    public void completeFromExpense(
            UUID occurrenceId, UUID recurringId, String expenseId, UUID groupId) {
        if (recurringId == null) {
            LOGGER.warn("Événement expense.created ignoré : recurringId absent");
            return;
        }
        Optional<RecurringExpense> recurringOptional = recurringExpenseRepository.findByIdForUpdate(recurringId);
        // Les identifiants viennent de l'appelant de POST /api/expenses : une dépense d'un autre
        // groupe ne doit pas pouvoir solder cette échéance.
        if (groupId != null && recurringOptional.isPresent()
                && !groupId.equals(recurringOptional.get().getGroupId())) {
            LOGGER.warn("Événement expense.created ignoré : le groupe {} n'est pas celui de la règle {}",
                    groupId, recurringId);
            return;
        }
        RecurringOccurrence occurrence = resolveOccurrence(occurrenceId, recurringId, expenseId);
        if (occurrence == null) {
            return;
        }
        occurrence = occurrenceRepository.findByIdForUpdate(occurrence.getId())
                .orElseThrow(RecurringNotFoundException::new);
        if (!recurringId.equals(occurrence.getRecurringExpenseId())) {
            LOGGER.warn("Événement expense.created ignoré : recurringId {} ne correspond pas à l'occurrence {}",
                    recurringId, occurrence.getId());
            return;
        }
        if (occurrence.getStatus() == OccurrenceStatus.CREATED) {
            return;
        }

        occurrence.setStatus(OccurrenceStatus.CREATED);
        if (expenseId != null && !expenseId.isBlank()) {
            occurrence.setExpenseId(expenseId);
        }
        occurrenceRepository.save(occurrence);

        if (recurringOptional.isPresent()) {
            RecurringExpense recurring = recurringOptional.get();
            if (occurrence.getScheduledDate().equals(recurring.getNextDueDate())) {
                recurring.setNextDueDate(recurringService.computeNextDueDate(
                        recurring.getNextDueDate(), recurring.getFrequency()));
                recurringExpenseRepository.save(recurring);
            }
        }
    }

    private void publishOccurrenceReady(RecurringExpense recurring, RecurringOccurrence occurrence) {
        try {
            eventPublisher.publishOccurrenceReady(recurring, occurrence);
            occurrence.setNotifiedAt(Instant.now());
            occurrenceRepository.save(occurrence);
        } catch (RuntimeException exception) {
            LOGGER.warn("Impossible de publier l'occurrence {} ; elle sera retentée au prochain passage",
                    occurrence.getId(), exception);
        }
    }

    private RecurringOccurrence resolveOccurrence(UUID occurrenceId, UUID recurringId, String expenseId) {
        if (occurrenceId != null) {
            // Verrou dès la première lecture : l'événement peut arriver avant la fin du déclenchement,
            // et une entité lue sans verrou garderait l'ancien état.
            return occurrenceRepository.findByIdForUpdate(occurrenceId).orElse(null);
        }
        if (expenseId != null && !expenseId.isBlank()) {
            List<RecurringOccurrence> matches = occurrenceRepository.findAllByExpenseId(expenseId);
            if (matches.size() == 1) {
                return matches.get(0);
            }
            if (matches.size() > 1) {
                LOGGER.warn("Événement expense.created ambigu pour expenseId {} : {} occurrences",
                        expenseId, matches.size());
                return null;
            }
        }

        List<RecurringOccurrence> candidates =
                occurrenceRepository.findAllByRecurringExpenseIdAndStatusIn(recurringId, INCOMPLETE_TRIGGER_STATUSES);
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        if (candidates.size() > 1) {
            LOGGER.warn("Événement expense.created ambigu pour recurringId {} : {} occurrences",
                    recurringId, candidates.size());
        }
        return null;
    }

    private RecurringExpense findOwnedRecurring(UUID recurringExpenseId, UUID payerId) {
        RecurringExpense recurring = recurringExpenseRepository.findById(recurringExpenseId)
                .orElseThrow(RecurringNotFoundException::new);
        if (!recurring.getPayerId().equals(payerId)) {
            throw new ForbiddenOperationException();
        }
        return recurring;
    }

    private RecurringOccurrence findOwnedOccurrenceForUpdate(UUID id, UUID payerId) {
        RecurringOccurrence occurrence = occurrenceRepository.findByIdForUpdate(id)
                .orElseThrow(RecurringNotFoundException::new);
        RecurringExpense recurring = recurringExpenseRepository.findById(occurrence.getRecurringExpenseId())
                .orElseThrow(RecurringNotFoundException::new);
        if (!recurring.getPayerId().equals(payerId)) {
            throw new ForbiddenOperationException();
        }
        return occurrence;
    }

    private void ensureNoDuplicate(UUID recurringExpenseId, LocalDate scheduledDate, UUID excludedId) {
        occurrenceRepository.findByRecurringExpenseIdAndScheduledDate(recurringExpenseId, scheduledDate)
                .filter(existing -> !existing.getId().equals(excludedId))
                .ifPresent(existing -> {
                    throw new ConflictOperationException(
                            "Une échéance existe déjà pour la date " + scheduledDate);
                });
    }
}
