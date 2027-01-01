package com.splitpay.expense.strategy;

import java.math.BigDecimal;
import java.util.List;

/**
 * Patron Strategy : chaque methode de repartition calcule les parts et valide la coherence des montants.
 */
public interface SplitStrategy {

    /** Methode de repartition prise en charge par cette strategie. */
    SplitType supports();

    /** Calcule les parts de chaque participant. La somme des parts est toujours egale au montant total. */
    List<ShareAllocation> allocate(BigDecimal totalAmount, List<ParticipantInput> participants);

    /** Verifie que des parts deja enregistrees sont coherentes avec le montant total (utilise a la confirmation). */
    void validateShares(BigDecimal totalAmount, List<ShareAllocation> shares);
}
