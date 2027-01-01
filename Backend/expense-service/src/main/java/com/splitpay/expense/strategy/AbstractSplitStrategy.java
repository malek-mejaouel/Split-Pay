package com.splitpay.expense.strategy;

import com.splitpay.expense.exception.InvalidSplitException;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Controles communs a toutes les strategies. */
abstract class AbstractSplitStrategy implements SplitStrategy {

    /** Controles de base : montant total positif, au moins un participant, pas de doublon. */
    protected BigDecimal checkBase(BigDecimal totalAmount, List<ParticipantInput> participants) {
        BigDecimal total = Money.normalize(totalAmount, "Le montant total");
        if (total.signum() <= 0) {
            throw new InvalidSplitException("Le montant total doit etre strictement positif");
        }
        if (participants == null || participants.isEmpty()) {
            throw new InvalidSplitException("Il faut au moins un participant");
        }
        Set<UUID> seen = new HashSet<>();
        for (ParticipantInput p : participants) {
            if (p == null || p.memberId() == null) {
                throw new InvalidSplitException("Chaque participant doit avoir un memberId");
            }
            if (!seen.add(p.memberId())) {
                throw new InvalidSplitException("Le membre " + p.memberId() + " apparait plusieurs fois");
            }
        }
        return total;
    }

    /** Par defaut : la somme des parts doit etre exactement egale au montant total. */
    @Override
    public void validateShares(BigDecimal totalAmount, List<ShareAllocation> shares) {
        BigDecimal total = Money.normalize(totalAmount, "Le montant total");
        BigDecimal sum = BigDecimal.ZERO.setScale(Money.SCALE);
        for (ShareAllocation s : shares) {
            sum = sum.add(Money.normalize(s.amountDue(), "Le montant de la part du membre " + s.memberId()));
        }
        if (sum.compareTo(total) != 0) {
            throw new InvalidSplitException("La somme des parts (" + sum.toPlainString()
                    + ") doit etre egale au montant de la depense (" + total.toPlainString()
                    + "). Ecart : " + total.subtract(sum).toPlainString());
        }
    }
}
