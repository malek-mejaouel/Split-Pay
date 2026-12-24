package com.splitpay.expense.strategy;

import com.splitpay.expense.exception.InvalidSplitException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Utilitaires de calcul monetaire : toutes les sommes sont en BigDecimal avec 2 decimales. */
public final class Money {

    public static final int SCALE = 2;
    public static final BigDecimal CENT = new BigDecimal("0.01");
    public static final BigDecimal HUNDRED = new BigDecimal("100");

    private Money() {
    }

    /** Ramene la valeur a 2 decimales ; refuse les valeurs avec plus de 2 decimales (pas d'arrondi silencieux). */
    public static BigDecimal normalize(BigDecimal value, String fieldName) {
        if (value == null) {
            throw new InvalidSplitException(fieldName + " est obligatoire");
        }
        if (value.stripTrailingZeros().scale() > SCALE) {
            throw new InvalidSplitException(fieldName + " ne doit pas avoir plus de 2 decimales (recu : "
                    + value.toPlainString() + ")");
        }
        return value.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    /** Somme d'une liste de montants (0.00 si vide). */
    public static BigDecimal sum(Iterable<BigDecimal> values) {
        BigDecimal total = BigDecimal.ZERO.setScale(SCALE);
        for (BigDecimal v : values) {
            total = total.add(v);
        }
        return total;
    }
}
