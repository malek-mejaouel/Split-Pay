package tn.esprit.splitpay.settlement.service;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.settlement.dto.BalanceResponse;
import tn.esprit.splitpay.settlement.entity.DebtStatus;
import tn.esprit.splitpay.settlement.repository.DebtRepository;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BalanceService {

    private static final Set<DebtStatus> OPEN =
            EnumSet.of(DebtStatus.PENDING, DebtStatus.PARTIALLY_PAID, DebtStatus.OVERDUE);

    private final DebtRepository debtRepository;

    /** My position in a group: total I owe, total owed to me, net = owed to me - I owe. */
    @Transactional(readOnly = true)
    public BalanceResponse groupBalance(UUID userId, UUID groupId) {
        BigDecimal iOwe = debtRepository.sumOwedBy(groupId, userId, OPEN);
        BigDecimal owedToMe = debtRepository.sumOwedTo(groupId, userId, OPEN);
        return new BalanceResponse(groupId, userId, iOwe, owedToMe, owedToMe.subtract(iOwe));
    }
}
