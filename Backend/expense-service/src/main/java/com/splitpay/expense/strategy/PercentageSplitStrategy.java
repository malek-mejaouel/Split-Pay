package com.splitpay.expense.strategy;

import com.splitpay.expense.exception.InvalidSplitException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Repartition par pourcentage. Exemple : 120 DT en 50 % / 25 % / 15 % / 10 % = 60 / 30 / 18 / 12.
 * Les pourcentages doivent totaliser exactement 100.
 * Arrondi : "methode du plus fort reste" - chaque part est arrondie vers le bas au centime, puis les
 * centimes manquants vont aux parts dont la partie decimale perdue est la plus grande.
 */
@Component
public class PercentageSplitStrategy extends AbstractSplitStrategy {

    @Override
    public SplitType supports() {
        return SplitType.PERCENTAGE;
    }

    @Override
    public List<ShareAllocation> allocate(BigDecimal totalAmount, List<ParticipantInput> participants) {
        BigDecimal total = checkBase(totalAmount, participants);
        int n = participants.size();

        BigDecimal[] percentages = new BigDecimal[n];
        BigDecimal percentSum = BigDecimal.ZERO;
        for (int i = 0; i < n; i++) {
            ParticipantInput p = participants.get(i);
            BigDecimal pct = Money.normalize(p.percentage(), "Le pourcentage du membre " + p.memberId());
            if (pct.signum() <= 0 || pct.compareTo(Money.HUNDRED) > 0) {
                throw new InvalidSplitException("Le pourcentage du membre " + p.memberId()
                        + " doit etre compris entre 0 (exclu) et 100");
            }
            percentages[i] = pct;
            percentSum = percentSum.add(pct);
        }
        if (percentSum.compareTo(Money.HUNDRED) != 0) {
            throw new InvalidSplitException("La somme des pourcentages doit etre egale a 100 (actuel : "
                    + percentSum.toPlainString() + ")");
        }

        BigDecimal[] base = new BigDecimal[n];
        BigDecimal[] lost = new BigDecimal[n];
        BigDecimal baseSum = BigDecimal.ZERO.setScale(Money.SCALE);
        for (int i = 0; i < n; i++) {
            BigDecimal exact = total.multiply(percentages[i]).movePointLeft(2);
            base[i] = exact.setScale(Money.SCALE, RoundingMode.DOWN);
            lost[i] = exact.subtract(base[i]);
            baseSum = baseSum.add(base[i]);
        }

        int remainingCents = total.subtract(baseSum).movePointRight(Money.SCALE).intValueExact();
        boolean[] gets = new boolean[n];
        for (int k = 0; k < remainingCents; k++) {
            int best = -1;
            for (int i = 0; i < n; i++) {
                if (!gets[i] && (best == -1 || lost[i].compareTo(lost[best]) > 0)) {
                    best = i;
                }
            }
            gets[best] = true;
        }

        List<ShareAllocation> result = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            BigDecimal amount = gets[i] ? base[i].add(Money.CENT) : base[i];
            ParticipantInput p = participants.get(i);
            result.add(new ShareAllocation(p.memberId(), amount, percentages[i], p.description()));
        }
        return result;
    }

    @Override
    public void validateShares(BigDecimal totalAmount, List<ShareAllocation> shares) {
        BigDecimal percentSum = BigDecimal.ZERO;
        for (ShareAllocation s : shares) {
            BigDecimal pct = Money.normalize(s.percentage(), "Le pourcentage du membre " + s.memberId());
            percentSum = percentSum.add(pct);
        }
        if (percentSum.compareTo(Money.HUNDRED) != 0) {
            throw new InvalidSplitException("La somme des pourcentages doit etre egale a 100 (actuel : "
                    + percentSum.toPlainString() + ")");
        }
        super.validateShares(totalAmount, shares);
    }
}
