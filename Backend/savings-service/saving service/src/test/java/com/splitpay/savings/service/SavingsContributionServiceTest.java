package com.splitpay.savings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.splitpay.savings.client.WalletClient;
import com.splitpay.savings.client.dto.SavingsDebitResponse;
import com.splitpay.savings.dto.ContributionCreateRequest;
import com.splitpay.savings.dto.ContributionStatusRequest;
import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.entity.GoalStatus;
import com.splitpay.savings.entity.SavingsContribution;
import com.splitpay.savings.entity.SavingsGoal;
import com.splitpay.savings.exception.ApiException;
import com.splitpay.savings.exception.ErrorCode;
import com.splitpay.savings.exception.ResourceNotFoundException;
import com.splitpay.savings.messaging.EventPublisher;
import com.splitpay.savings.repository.SavingsContributionRepository;
import com.splitpay.savings.repository.SavingsGoalRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsContributionServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID GOAL_ID = UUID.randomUUID();
    private static final UUID CONTRIBUTION_ID = UUID.randomUUID();

    @Mock
    private SavingsContributionRepository contributionRepository;

    @Mock
    private SavingsGoalRepository goalRepository;

    @Mock
    private SavingsGoalService goalService;

    @Mock
    private WalletClient walletClient;

    @Mock
    private EventPublisher eventPublisher;

    private SavingsContributionService service;

    @BeforeEach
    void setUp() {
        service = new SavingsContributionService(contributionRepository, goalRepository, goalService,
                walletClient, eventPublisher);
    }

    @Test
    void createsContributionAsPending() {
        SavingsGoal goal = goal(GoalStatus.IN_PROGRESS);
        when(goalService.loadOwnedGoal(USER_ID, GOAL_ID)).thenReturn(goal);
        when(contributionRepository.save(any(SavingsContribution.class))).thenAnswer(call -> {
            SavingsContribution contribution = call.getArgument(0);
            contribution.setId(CONTRIBUTION_ID);
            return contribution;
        });

        var response = service.create(USER_ID, GOAL_ID,
                new ContributionCreateRequest(new BigDecimal("10.25"), null, null, "Monthly saving"));

        assertThat(response.status()).isEqualTo(ContributionStatus.PENDING);
        assertThat(response.amount()).isEqualByComparingTo("10.25");
        assertThat(response.contributionDate()).isEqualTo(LocalDate.now());
    }

    @Test
    void completionUpdatesGoalProgressStatus() {
        SavingsGoal goal = goal(GoalStatus.IN_PROGRESS);
        SavingsContribution contribution = SavingsContribution.builder()
                .id(CONTRIBUTION_ID)
                .goalId(GOAL_ID)
                .amount(new BigDecimal("100.00"))
                .contributionDate(LocalDate.now())
                .status(ContributionStatus.PENDING)
                .build();
        when(contributionRepository.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
        when(goalRepository.findByIdAndUserId(GOAL_ID, USER_ID)).thenReturn(Optional.of(goal));
        when(goalService.loadOwnedGoal(USER_ID, GOAL_ID)).thenReturn(goal);
        UUID transactionId = UUID.randomUUID();
        when(walletClient.debit(any())).thenReturn(new SavingsDebitResponse(transactionId, BigDecimal.TEN));
        when(contributionRepository.saveAndFlush(contribution)).thenReturn(contribution);
        when(contributionRepository.sumAmountByGoalIdAndStatus(GOAL_ID, ContributionStatus.COMPLETED))
                .thenReturn(new BigDecimal("100.00"));
        when(goalRepository.save(goal)).thenReturn(goal);

        var response = service.updateStatus(USER_ID, CONTRIBUTION_ID,
                new ContributionStatusRequest(ContributionStatus.COMPLETED));

        assertThat(response.status()).isEqualTo(ContributionStatus.COMPLETED);
        assertThat(contribution.getTransactionId()).isEqualTo(transactionId);
        assertThat(goal.getStatus()).isEqualTo(GoalStatus.REACHED);
        verify(goalRepository).save(goal);
    }

    @Test
    void staysPendingWhenTheWalletRefuses() {
        SavingsContribution contribution = SavingsContribution.builder()
                .id(CONTRIBUTION_ID)
                .goalId(GOAL_ID)
                .amount(new BigDecimal("100.00"))
                .status(ContributionStatus.PENDING)
                .build();
        SavingsGoal goal = goal(GoalStatus.IN_PROGRESS);
        when(contributionRepository.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
        when(goalRepository.findByIdAndUserId(GOAL_ID, USER_ID)).thenReturn(Optional.of(goal));
        when(goalService.loadOwnedGoal(USER_ID, GOAL_ID)).thenReturn(goal);
        when(walletClient.debit(any())).thenThrow(new ApiException(ErrorCode.INSUFFICIENT_FUNDS, "too low"));

        assertThatThrownBy(() -> service.updateStatus(USER_ID, CONTRIBUTION_ID,
                new ContributionStatusRequest(ContributionStatus.COMPLETED)))
                .isInstanceOf(ApiException.class);

        assertThat(contribution.getStatus()).isEqualTo(ContributionStatus.PENDING);
    }

    @Test
    void hidesContributionOwnedByAnotherUser() {
        SavingsContribution contribution = SavingsContribution.builder()
                .id(CONTRIBUTION_ID)
                .goalId(GOAL_ID)
                .build();
        when(contributionRepository.findById(CONTRIBUTION_ID)).thenReturn(Optional.of(contribution));
        when(goalRepository.findByIdAndUserId(GOAL_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(USER_ID, CONTRIBUTION_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private SavingsGoal goal(GoalStatus status) {
        return SavingsGoal.builder()
                .id(GOAL_ID)
                .userId(USER_ID)
                .name("Goal")
                .targetAmount(new BigDecimal("100.00"))
                .status(status)
                .build();
    }
}
