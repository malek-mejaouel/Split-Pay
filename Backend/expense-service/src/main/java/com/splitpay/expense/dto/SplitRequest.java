package com.splitpay.expense.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record SplitRequest(
        @NotEmpty(message = "participants ne peut pas etre vide") List<@Valid SplitParticipant> participants) {
}
