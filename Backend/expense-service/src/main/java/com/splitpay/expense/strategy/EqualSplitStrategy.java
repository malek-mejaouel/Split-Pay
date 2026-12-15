package com.splitpay.expense.strategy;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Repartition egalitaire. Exemple : 120 DT entre 4 membres = 30 DT chacun.
 * Arrondi : la part de base est arrondie vers le bas au centime ; les centimes restants sont
 * distribues un par un aux premiers participants (100.00 / 3 -> 33.34 + 33.33 + 33.33).
 */
@Component
public class EqualSplitStrategy extends AbstractSplitStrategy {

    @Override
    public SplitType supports() {
        return SplitType.EQUAL;
    }

    @Override
    public List<ShareAllocation> allocate(BigDecimal totalAmount, List<ParticipantInput> participants) {
        BigDecimal total = checkBase(totalAmount, participants);
        int n = participants.size();

        BigDecimal base = total.divide(BigDecimal.valueOf(n), Money.SCALE, RoundingMode.DOWN);
        int remainingCents = total.subtract(base.multiply(BigDecimal.valueOf(n)))
                .movePointRight(Money.SCALE).intValueExact();

        List<ShareAllocation> result = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            BigDecimal amount = i < remainingCents ? base.add(Money.CENT) : base;
            ParticipantInput p = participants.get(i);
            result.add(new ShareAllocation(p.memberId(), amount, null, p.description()));
        }
        return result;
    }
}
