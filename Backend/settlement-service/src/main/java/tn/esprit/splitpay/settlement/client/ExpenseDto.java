package tn.esprit.splitpay.settlement.client;

import java.math.BigDecimal;
import java.util.List;

public record ExpenseDto(Long id, Long groupId, Long payerId, String title, BigDecimal amount, String currency,
                         String status, List<ShareDto> shares) {

    public record ShareDto(Long memberId, BigDecimal amountDue) {
    }
}
