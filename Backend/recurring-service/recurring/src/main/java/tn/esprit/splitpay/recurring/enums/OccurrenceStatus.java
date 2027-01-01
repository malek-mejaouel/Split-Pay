package tn.esprit.splitpay.recurring.enums;

/**
 * Cycle de vie d'une echeance de depense recurrente.
 * <ul>
 *     <li>{@code PLANNED} : echeance planifiee, pas encore engagee.</li>
 *     <li>{@code CONFIRMED} : echeance confirmee (depense creee cote expense-service).</li>
 *     <li>{@code CREATED} : depense effectivement creee (confirmation recue de expense-service).</li>
 *     <li>{@code CANCELLED} : echeance annulee manuellement.</li>
 *     <li>{@code FAILED} : echec de l'appel a expense-service ; peut etre reessaye.</li>
 * </ul>
 * Correspondance avec l'ancien enum : PENDING -&gt; PLANNED, TRIGGERED -&gt; CONFIRMED,
 * COMPLETED -&gt; CREATED.
 */
public enum OccurrenceStatus {
    PLANNED,
    CONFIRMED,
    CANCELLED,
    CREATED,
    FAILED
}
