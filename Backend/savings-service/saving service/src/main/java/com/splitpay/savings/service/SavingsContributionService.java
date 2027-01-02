package com.splitpay.savings.service;

import com.splitpay.savings.client.WalletClient;
import com.splitpay.savings.client.dto.SavingsDebitRequest;
import com.splitpay.savings.dto.ContributionCreateRequest;
import com.splitpay.savings.dto.ContributionResponse;
import com.splitpay.savings.dto.ContributionStatusRequest;
import com.splitpay.savings.dto.ContributionUpdateRequest;
import com.splitpay.savings.dto.PageResponse;
import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.entity.GoalStatus;
import com.splitpay.savings.entity.SavingsContribution;
import com.splitpay.savings.entity.SavingsGoal;
import com.splitpay.savings.exception.ConflictException;
import com.splitpay.savings.exception.ErrorCode;
import com.splitpay.savings.exception.GoalExceptions;
import com.splitpay.savings.exception.ResourceNotFoundException;
import com.splitpay.savings.messaging.EventPublisher;
import com.splitpay.savings.messaging.EventTypes;
import com.splitpay.savings.messaging.payload.ContributionsCancelledPayload;
import com.splitpay.savings.repository.SavingsContributionRepository;
import com.splitpay.savings.repository.SavingsGoalRepository;
import com.splitpay.savings.util.Money;
import com.splitpay.savings.util.SortSupport;
import java.math.BigDecimal;
import java.time.LocalDate;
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

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class SavingsContributionService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("amount", "contributionDate", "status");

    private final SavingsContributionRepository contributionRepository;
    private final SavingsGoalRepository goalRepository;
    private final SavingsGoalService goalService;
    private final WalletClient walletClient;
    private final EventPublisher eventPublisher;

    @Transactional
    public ContributionResponse create(UUID userId, UUID goalId, ContributionCreateRequest request) {
        SavingsGoal goal = goalService.loadOwnedGoal(userId, goalId);
        if (goal.getStatus() != GoalStatus.IN_PROGRESS) {
            throw GoalExceptions.notEditable(goalId);
        }
        validateAmount(request.amount());
        UUID transactionId = request.transactionId();
        if (transactionId != null && contributionRepository.existsByTransactionId(transactionId)) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT,
                    "Cette transaction est deja associee a une contribution.");
        }

        SavingsContribution contribution = SavingsContribution.builder()
                .goalId(goalId)
                .amount(Money.normalize(request.amount()))
                .contributionDate(request.contributionDate() == null ? LocalDate.now() : request.contributionDate())
                .transactionId(transactionId)
                .description(normalizeDescription(request.description()))
                .status(ContributionStatus.PENDING)
                .build();
        return toResponse(contributionRepository.save(contribution));
    }

    public PageResponse<ContributionResponse> list(UUID userId, UUID goalId, ContributionStatus status,
                                                    int page, int size, String sort, String direction) {
        goalService.loadOwnedGoal(userId, goalId);
        Pageable pageable = PageRequest.of(page, size, SortSupport.resolve(sort, direction, SORTABLE_FIELDS));
        Page<SavingsContribution> result = status == null
                ? contributionRepository.findByGoalId(goalId, pageable)
                : contributionRepository.findByGoalIdAndStatus(goalId, status, pageable);
        return PageResponse.of(result, this::toResponse);
    }

    public ContributionResponse get(UUID userId, UUID contributionId) {
        return toResponse(loadOwnedContribution(userId, contributionId));
    }

    /** ADMIN: every contribution across all goals (paged). */
    public PageResponse<ContributionResponse> listAllContributions(ContributionStatus status,
                                                                   int page, int size,
                                                                   String sort, String direction) {
        Pageable pageable = PageRequest.of(page, size, SortSupport.resolve(sort, direction, SORTABLE_FIELDS));
        Page<SavingsContribution> result = (status == null)
                ? contributionRepository.findAll(pageable)
                : contributionRepository.findByStatus(status, pageable);
        return PageResponse.of(result, this::toResponse);
    }

    @Transactional
    public ContributionResponse update(UUID userId, UUID contributionId, ContributionUpdateRequest request) {
        SavingsContribution contribution = loadOwnedContribution(userId, contributionId);
        requirePending(contribution);
        validateAmount(request.amount());
        UUID transactionId = request.transactionId();
        if (transactionId != null && contributionRepository.existsByTransactionIdAndIdNot(
                transactionId, contributionId)) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT,
                    "Cette transaction est deja associee a une contribution.");
        }

        contribution.setAmount(Money.normalize(request.amount()));
        contribution.setContributionDate(request.contributionDate());
        contribution.setTransactionId(transactionId);
        contribution.setDescription(normalizeDescription(request.description()));
        return toResponse(contributionRepository.save(contribution));
    }

    @Transactional
    public ContributionResponse updateStatus(UUID userId, UUID contributionId,
                                             ContributionStatusRequest request) {
        SavingsContribution contribution = loadOwnedContribution(userId, contributionId);
        ContributionStatus next = request.status();
        if (contribution.getStatus() == next) {
            return toResponse(contribution);
        }
        requirePending(contribution);

        SavingsGoal goal = goalService.loadOwnedGoal(userId, contribution.getGoalId());
        if (goal.getStatus() == GoalStatus.CANCELLED && next == ContributionStatus.COMPLETED) {
            throw GoalExceptions.notEditable(goal.getId());
        }
        if (next == ContributionStatus.COMPLETED) {
            // Preleve d'abord : sans argent, la contribution reste PENDING.
            contribution.setTransactionId(walletClient.debit(new SavingsDebitRequest(contribution.getId(),
                    goal.getId(), goal.getName(), contribution.getAmount())).transactionId());
        } else {
            publishCancelled(userId, contribution);
        }
        contribution.setStatus(next);
        SavingsContribution saved = contributionRepository.saveAndFlush(contribution);
        refreshGoalStatus(goal);
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID contributionId) {
        SavingsContribution contribution = loadOwnedContribution(userId, contributionId);
        requirePending(contribution);
        contribution.setStatus(ContributionStatus.CANCELLED);
        contributionRepository.save(contribution);
        publishCancelled(userId, contribution);
    }

    /** Un essai de prelevement a pu aboutir sans reponse : le portefeuille rend l'argent s'il l'a pris. */
    private void publishCancelled(UUID userId, SavingsContribution contribution) {
        eventPublisher.publish(EventTypes.CONTRIBUTION_CANCELLED, new ContributionsCancelledPayload(
                userId, contribution.getGoalId(), List.of(contribution.getId())));
    }

    private SavingsContribution loadOwnedContribution(UUID userId, UUID contributionId) {
        SavingsContribution contribution = contributionRepository.findById(contributionId)
                .orElseThrow(() -> notFound(contributionId));
        if (goalRepository.findByIdAndUserId(contribution.getGoalId(), userId).isEmpty()) {
            throw notFound(contributionId);
        }
        return contribution;
    }

    private void refreshGoalStatus(SavingsGoal goal) {
        BigDecimal saved = contributionRepository.sumAmountByGoalIdAndStatus(
                goal.getId(), ContributionStatus.COMPLETED);
        BigDecimal total = saved == null ? Money.ZERO : saved;
        if (goal.getStatus() != GoalStatus.CANCELLED) {
            GoalStatus previousStatus = goal.getStatus();
            goal.setStatus(total.compareTo(goal.getTargetAmount()) >= 0
                    ? GoalStatus.REACHED : GoalStatus.IN_PROGRESS);
            goalRepository.save(goal);
            // Publie goal.reached (asynchrone vers user-service) si la limite vient d'etre franchie.
            goalService.publishGoalReachedIfTransitioned(goal, previousStatus);
        }
    }

    private void requirePending(SavingsContribution contribution) {
        if (contribution.getStatus() != ContributionStatus.PENDING) {
            throw new ConflictException(ErrorCode.CONTRIBUTION_NOT_EDITABLE,
                    "Seule une contribution en attente peut etre modifiee ou annulee.");
        }
    }

    private void validateAmount(BigDecimal amount) {
        if (!Money.isValidAmount(amount)) {
            throw com.splitpay.savings.exception.BadRequestException.invalidAmount(
                    "Le montant de la contribution doit etre positif et comporter au maximum 2 decimales.");
        }
    }

    private String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    private ContributionResponse toResponse(SavingsContribution contribution) {
        return new ContributionResponse(
                contribution.getId(),
                contribution.getGoalId(),
                contribution.getAmount(),
                contribution.getContributionDate(),
                contribution.getTransactionId(),
                contribution.getDescription(),
                contribution.getStatus());
    }

    private ResourceNotFoundException notFound(UUID contributionId) {
        return new ResourceNotFoundException(
                "Aucune contribution trouvee avec l'identifiant " + contributionId + ".");
    }
}
