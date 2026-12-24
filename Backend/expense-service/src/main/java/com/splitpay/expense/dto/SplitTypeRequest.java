package com.splitpay.expense.dto;

import com.splitpay.expense.strategy.SplitType;
import jakarta.validation.constraints.NotNull;

public record SplitTypeRequest(
        @NotNull(message = "splitType est obligatoire (EQUAL, PERCENTAGE ou EXACT)") SplitType splitType) {
}
