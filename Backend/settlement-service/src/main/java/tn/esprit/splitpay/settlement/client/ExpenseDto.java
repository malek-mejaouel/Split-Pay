package tn.esprit.splitpay.settlement.client;

import java.util.UUID;

import java.math.BigDecimal;
import java.util.List;

public record ExpenseDto(String id, UUID groupId, UUID payerId, String title, BigDecimal amount, String currency,
                         String status, List<ShareDto> shares) {

    public record ShareDto(UUID memberId, BigDecimal amountDue) {
    }
}
