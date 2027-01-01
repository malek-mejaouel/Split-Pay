package com.splitpay.expense.strategy;

import com.splitpay.expense.exception.InvalidSplitException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Repartition personnalisee : chaque membre definit son montant (type EXACT).
 * Aucun arrondi n'est applique : les montants saisis doivent totaliser exactement le montant de la depense.
 */
@Component
public class CustomSplitStrategy extends AbstractSplitStrategy {

    @Override
    public SplitType supports() {
        return SplitType.EXACT;
    }

    @Override
    public List<ShareAllocation> allocate(BigDecimal totalAmount, List<ParticipantInput> participants) {
        BigDecimal total = checkBase(totalAmount, participants);

        List<ShareAllocation> result = new ArrayList<>(participants.size());
        BigDecimal sum = BigDecimal.ZERO.setScale(Money.SCALE);
        for (ParticipantInput p : participants) {
            BigDecimal amount = Money.normalize(p.amount(), "Le montant du membre " + p.memberId());
            if (amount.signum() <= 0) {
                throw new InvalidSplitException("Le montant du membre " + p.memberId() + " doit etre strictement positif");
            }
            sum = sum.add(amount);
            result.add(new ShareAllocation(p.memberId(), amount, null, p.description()));
        }
        if (sum.compareTo(total) != 0) {
            throw new InvalidSplitException("La somme des montants (" + sum.toPlainString()
                    + ") doit etre egale au montant de la depense (" + total.toPlainString()
                    + "). Ecart : " + total.subtract(sum).toPlainString());
        }
        return result;
    }
}
