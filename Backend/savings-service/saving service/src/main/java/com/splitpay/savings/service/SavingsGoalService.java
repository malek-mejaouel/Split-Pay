package com.splitpay.savings.service;

import com.splitpay.savings.config.SavingsProperties;
import com.splitpay.savings.dto.GoalCreateRequest;
import com.splitpay.savings.dto.GoalResponse;
import com.splitpay.savings.dto.GoalUpdateRequest;
import com.splitpay.savings.dto.PageResponse;
import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.entity.GoalStatus;
import com.splitpay.savings.entity.SavingsContribution;
import com.splitpay.savings.entity.SavingsGoal;
import java.util.stream.Stream;
import com.splitpay.savings.messaging.payload.ContributionsCancelledPayload;
import com.splitpay.savings.exception.BadRequestException;
import com.splitpay.savings.exception.ConflictException;
import com.splitpay.savings.exception.ErrorCode;
import com.splitpay.savings.exception.GoalExceptions;
import com.splitpay.savings.mapper.SavingsGoalMapper;
import com.splitpay.savings.messaging.EventPublisher;
import com.splitpay.savings.messaging.EventTypes;
import com.splitpay.savings.messaging.payload.GoalCreatedPayload;
import com.splitpay.savings.messaging.payload.GoalReachedPayload;
import com.splitpay.savings.repository.SavingsContributionRepository;
import com.splitpay.savings.repository.SavingsGoalRepository;
import com.splitpay.savings.util.Money;
import com.splitpay.savings.util.SortSupport;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestion des objectifs d'epargne appartenant a l'utilisateur authentifie.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class SavingsGoalService {

    /** Champs de tri autorises (liste blanche). */
    public static final Set<String> SORTABLE_FIELDS =
            Set.of("createdAt", "deadline", "name", "targetAmount", "status");

    private final SavingsGoalRepository goalRepository;
    private final SavingsContributionRepository contributionRepository;
    private final SavingsGoalMapper goalMapper;
    private final SavingsProperties properties;
    private final UserGateway userGateway;
    private final EventPublisher eventPublisher;

    /* ===================== Commandes ===================== */

    @Transactional
    public GoalResponse createGoal(UUID userId, GoalCreateRequest request) {
        // KYC gate (appel synchrone vers user-service) : aucun objectif ne peut
        // etre cree tant que le KYC de l'utilisateur n'est pas VALIDATED.
        userGateway.requireValidatedKyc(userId);

        String name = trimAndValidateName(request.name());
        validateTargetAmount(request.targetAmount());

        int maxGoals = properties.getGoal().getMaxInProgressPerUser();
        long inProgress = goalRepository.countByUserIdAndStatus(userId, GoalStatus.IN_PROGRESS);
        if (inProgress >= maxGoals) {
            throw GoalExceptions.limitReached(maxGoals);
        }
        if (goalRepository.existsByUserIdAndNameIgnoreCase(userId, name)) {
            throw GoalExceptions.nameDuplicate(name);
        }

        SavingsGoal goal = SavingsGoal.builder()
                .userId(userId)
                .name(name)
                .description(normalizeDescription(request.description()))
                .targetAmount(Money.normalize(request.targetAmount()))
                .deadline(request.deadline())
                .status(GoalStatus.IN_PROGRESS)
                .createdAt(LocalDateTime.now())
                .build();
        SavingsGoal saved = goalRepository.save(goal);
        log.info("Objectif {} cree pour l'utilisateur {}", saved.getId(), userId);
        eventPublisher.publish(EventTypes.GOAL_CREATED, new GoalCreatedPayload(
                saved.getId(), saved.getUserId(), saved.getName(), saved.getTargetAmount()));
        return toResponse(saved);
    }

    @Transactional
    public GoalResponse updateGoal(UUID userId, UUID goalId, GoalUpdateRequest request) {
        String name = trimAndValidateName(request.name());
        validateTargetAmount(request.targetAmount());

        SavingsGoal goal = loadOwnedGoal(userId, goalId);
        if (goal.getStatus() != GoalStatus.IN_PROGRESS) {
            throw GoalExceptions.notEditable(goalId);
        }
        BigDecimal currentAmount = currentAmount(goal.getId());
        if (request.targetAmount().compareTo(currentAmount) < 0) {
            throw GoalExceptions.targetBelowCurrent();
        }
        if (goalRepository.existsByUserIdAndNameIgnoreCaseAndIdNot(userId, name, goalId)) {
            throw GoalExceptions.nameDuplicate(name);
        }

        goal.setName(name);
        goal.setDescription(normalizeDescription(request.description()));
        goal.setTargetAmount(Money.normalize(request.targetAmount()));
        goal.setDeadline(request.deadline());
        GoalStatus previousStatus = goal.getStatus();
        updateGoalStatus(goal, currentAmount);
        publishGoalReachedIfTransitioned(goal, previousStatus);
        return toResponse(goalRepository.save(goal));
    }

    /** Suppression logique : passage du statut a CANCELLED. */
    @Transactional
    public void deleteGoal(UUID userId, UUID goalId) {
        SavingsGoal goal = loadOwnedGoal(userId, goalId);
        cancelGoal(goal);
    }

    /** ADMIN: logically cancel any goal without deleting its financial history. */
    @Transactional
    public void cancelGoalAsAdmin(UUID goalId) {
        SavingsGoal goal = goalRepository.findById(goalId)
                .orElseThrow(() -> GoalExceptions.notFound(goalId));
        cancelGoal(goal);
    }

    private void cancelGoal(SavingsGoal goal) {
        if (goal.getStatus() == GoalStatus.CANCELLED) {
            return;
        }
        goal.setStatus(GoalStatus.CANCELLED);
        List<SavingsContribution> pending =
                contributionRepository.findByGoalIdAndStatus(goal.getId(), ContributionStatus.PENDING);
        List<SavingsContribution> completed =
                contributionRepository.findByGoalIdAndStatus(goal.getId(), ContributionStatus.COMPLETED);
        pending.forEach(contribution -> contribution.setStatus(ContributionStatus.CANCELLED));
        goalRepository.save(goal);
        // Le portefeuille rend l'argent deja verse.
        List<UUID> contributionIds = Stream.concat(completed.stream(), pending.stream())
                .map(SavingsContribution::getId).toList();
        if (!contributionIds.isEmpty()) {
            eventPublisher.publish(EventTypes.GOAL_CANCELLED,
                    new ContributionsCancelledPayload(goal.getUserId(), goal.getId(), contributionIds));
        }
        log.info("Objectif {} annule (suppression logique)", goal.getId());
    }

    /* ===================== Requetes ===================== */

    /**
     * Liste paginee des objectifs du compte connecte.
     * Sans filtre de statut, les objectifs CANCELLED sont exclus.
     */
    public PageResponse<GoalResponse> listGoals(UUID userId, GoalStatus status, int page, int size,
                                                String sort, String direction) {
        Pageable pageable = PageRequest.of(page, size, SortSupport.resolve(sort, direction, SORTABLE_FIELDS));
        Page<SavingsGoal> result = (status == null)
                ? goalRepository.findByUserIdAndStatusNot(userId, GoalStatus.CANCELLED, pageable)
                : goalRepository.findByUserIdAndStatus(userId, status, pageable);
        return PageResponse.of(result, this::toResponse);
    }

    public GoalResponse getGoal(UUID userId, UUID goalId) {
        return toResponse(loadOwnedGoal(userId, goalId));
    }

    /** ADMIN: every goal across all users (paged). */
    public PageResponse<GoalResponse> listAllGoals(GoalStatus status, int page, int size,
                                                  String sort, String direction) {
        Pageable pageable = PageRequest.of(page, size, SortSupport.resolve(sort, direction, SORTABLE_FIELDS));
        Page<SavingsGoal> result = (status == null)
                ? goalRepository.findAll(pageable)
                : goalRepository.findByStatus(status, pageable);
        return PageResponse.of(result, this::toResponse);
    }

    /* ===================== Helpers ===================== */

    /**
     * Charge un objectif en verifiant qu'il appartient a l'utilisateur :
     * un objectif d'un autre utilisateur est traite comme inexistant (404, jamais 403).
     */
    public SavingsGoal loadOwnedGoal(UUID userId, UUID goalId) {
        return goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> GoalExceptions.notFound(goalId));
    }

    private GoalResponse toResponse(SavingsGoal goal) {
        BigDecimal saved = currentAmount(goal.getId());
        updateGoalStatus(goal, saved);
        return goalMapper.toResponse(goal, saved);
    }

    private BigDecimal currentAmount(UUID goalId) {
        BigDecimal total = contributionRepository.sumAmountByGoalIdAndStatus(goalId, ContributionStatus.COMPLETED);
        return total == null ? Money.ZERO : Money.normalize(total);
    }

    private void updateGoalStatus(SavingsGoal goal, BigDecimal saved) {
        if (goal.getStatus() != GoalStatus.CANCELLED) {
            goal.setStatus(saved.compareTo(goal.getTargetAmount()) >= 0
                    ? GoalStatus.REACHED : GoalStatus.IN_PROGRESS);
        }
    }

    /**
     * Publie {@code goal.reached} uniquement lorsque le statut bascule effectivement
     * vers REACHED : un objectif deja atteint ne re-emet pas d'evenement a chaque
     * lecture ou mise a jour.
     * <p>
     * Appele apres le commit (outbox transactionnelle de {@link EventPublisher}).
     * Expose aux autres services (ex. {@code SavingsContributionService}) pour
     * centraliser la regle.
     */
    public void publishGoalReachedIfTransitioned(SavingsGoal goal, GoalStatus previousStatus) {
        if (previousStatus != GoalStatus.REACHED && goal.getStatus() == GoalStatus.REACHED) {
            eventPublisher.publish(EventTypes.GOAL_REACHED, new GoalReachedPayload(
                    goal.getId(), goal.getUserId(), goal.getName(), goal.getTargetAmount()));
            log.info("Objectif {} atteint par l'utilisateur {}", goal.getId(), goal.getUserId());
        }
    }

    /** Trim automatique puis revalidation metier du nom. */
    private String trimAndValidateName(String rawName) {
        String name = rawName == null ? null : rawName.trim();
        if (name == null || name.isEmpty()) {
            throw new BadRequestException(ErrorCode.VALIDATION_ERROR, "Le nom de l'objectif est obligatoire.");
        }
        return name;
    }

    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.trim();
    }

    /** Revalidation metier du montant cible. */
    private void validateTargetAmount(BigDecimal targetAmount) {
        if (!Money.isValidAmount(targetAmount)) {
            throw BadRequestException.invalidAmount(
                    "Le montant cible doit etre strictement positif et comporter au maximum 2 decimales.");
        }
    }
}
