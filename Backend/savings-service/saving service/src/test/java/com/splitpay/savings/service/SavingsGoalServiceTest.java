package com.splitpay.savings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.splitpay.savings.config.SavingsProperties;
import com.splitpay.savings.dto.GoalCreateRequest;
import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.entity.GoalStatus;
import com.splitpay.savings.entity.SavingsGoal;
import com.splitpay.savings.mapper.SavingsGoalMapper;
import com.splitpay.savings.messaging.EventPublisher;
import com.splitpay.savings.messaging.EventTypes;
import com.splitpay.savings.messaging.payload.GoalReachedPayload;
import com.splitpay.savings.repository.SavingsContributionRepository;
import com.splitpay.savings.repository.SavingsGoalRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsGoalServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID GOAL_ID = UUID.randomUUID();

    @Mock
    private SavingsGoalRepository goalRepository;

    @Mock
    private SavingsContributionRepository contributionRepository;

    @Mock
    private UserGateway userGateway;

    @Mock
    private EventPublisher eventPublisher;

    private SavingsGoalService service;

    @BeforeEach
    void setUp() {
        SavingsProperties properties = new SavingsProperties();
        service = new SavingsGoalService(goalRepository, contributionRepository,
                new SavingsGoalMapper(), properties, userGateway, eventPublisher);
    }

    @Test
    void createsGoalForJwtOwnerAndStartsWithZeroProgress() {
        when(goalRepository.countByUserIdAndStatus(USER_ID, GoalStatus.IN_PROGRESS)).thenReturn(0L);
        when(goalRepository.existsByUserIdAndNameIgnoreCase(USER_ID, "Trip")).thenReturn(false);
        when(goalRepository.save(any(SavingsGoal.class))).thenAnswer(call -> {
            SavingsGoal goal = call.getArgument(0);
            goal.setId(GOAL_ID);
            return goal;
        });
        when(contributionRepository.sumAmountByGoalIdAndStatus(GOAL_ID, ContributionStatus.COMPLETED))
                .thenReturn(BigDecimal.ZERO);

        var result = service.createGoal(USER_ID,
                new GoalCreateRequest(" Trip ", "Holiday", new BigDecimal("1200.00"), null));

        assertThat(result.id()).isEqualTo(GOAL_ID);
        assertThat(result.userId()).isEqualTo(USER_ID);
        assertThat(result.name()).isEqualTo("Trip");
        assertThat(result.description()).isEqualTo("Holiday");
        assertThat(result.currentAmount()).isEqualByComparingTo("0.00");
        assertThat(result.status()).isEqualTo(GoalStatus.IN_PROGRESS);
    }

    @Test
    void computesProgressOnlyFromCompletedContributions() {
        SavingsGoal goal = SavingsGoal.builder()
                .id(GOAL_ID)
                .userId(USER_ID)
                .name("Trip")
                .targetAmount(new BigDecimal("100.00"))
                .status(GoalStatus.IN_PROGRESS)
                .build();
        when(goalRepository.findByIdAndUserId(GOAL_ID, USER_ID)).thenReturn(Optional.of(goal));
        when(contributionRepository.sumAmountByGoalIdAndStatus(GOAL_ID, ContributionStatus.COMPLETED))
                .thenReturn(new BigDecimal("75.50"));

        var result = service.getGoal(USER_ID, GOAL_ID);

        assertThat(result.currentAmount()).isEqualByComparingTo("75.50");
        assertThat(result.status()).isEqualTo(GoalStatus.IN_PROGRESS);
    }

    @Test
    void publishesGoalReachedOnceWithTheGoalName() {
        SavingsGoal goal = SavingsGoal.builder()
                .id(GOAL_ID)
                .userId(USER_ID)
                .name("Trip")
                .targetAmount(new BigDecimal("100.00"))
                .status(GoalStatus.REACHED)
                .build();

        service.publishGoalReachedIfTransitioned(goal, GoalStatus.IN_PROGRESS);
        service.publishGoalReachedIfTransitioned(goal, GoalStatus.REACHED);

        verify(eventPublisher).publish(EventTypes.GOAL_REACHED,
                new GoalReachedPayload(GOAL_ID, USER_ID, "Trip", new BigDecimal("100.00")));
        verifyNoMoreInteractions(eventPublisher);
    }
}
