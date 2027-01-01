package tn.esprit.splitpay.recurring.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Charge utile de l'evenement {@code RecurringOccurrenceReady} (routing key
 * {@code recurring.occurrence.ready}). Publiee vers le notification-service
 * lorsqu'une echeance approche : l'utilisateur est notifie qu'il peut consulter,
 * valider et declencher l'occurrence manuellement.
 */
public record RecurringOccurrenceReady(
        UUID occurrenceId,
        UUID recurringId,
        UUID groupId,
        UUID memberId,
        String title,
        BigDecimal amount,
        String currency,
        LocalDate dueDate
) {
}
