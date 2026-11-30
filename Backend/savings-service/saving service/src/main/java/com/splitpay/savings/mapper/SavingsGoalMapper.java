package com.splitpay.savings.mapper;

import com.splitpay.savings.dto.GoalResponse;
import com.splitpay.savings.entity.SavingsGoal;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class SavingsGoalMapper {

    public GoalResponse toResponse(SavingsGoal goal, BigDecimal currentAmount) {
        return new GoalResponse(
                goal.getId(),
                goal.getUserId(),
                goal.getName(),
                goal.getDescription(),
                goal.getTargetAmount(),
                currentAmount,
                goal.getDeadline(),
                goal.getStatus(),
                goal.getCreatedAt());
    }
}
