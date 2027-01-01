package tn.esprit.splitpay.recurring.scheduler;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.repository.RecurringExpenseRepository;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;

import java.time.LocalDate;

/**
 * Planification automatique des rappels d'echeance.
 * <p>
 * V1 : desactivee par defaut ({@code recurring.scheduler.enabled=false}). Aucune
 * depense n'est generee automatiquement : l'utilisateur consulte, valide et
 * declenche manuellement (POST /api/recurring/occurrences/{id}/trigger). Cette
 * planification est conservee comme evolution future ; l'activer en passant la
 * propriete a {@code true}.
 */
@Component
@ConditionalOnProperty(name = "recurring.scheduler.enabled", havingValue = "true")
public class RecurringScheduler {
    private final RecurringExpenseRepository recurringExpenseRepository;
    private final RecurringOccurrenceService occurrenceService;
    private final int advanceDays;

    public RecurringScheduler(
            RecurringExpenseRepository recurringExpenseRepository,
            RecurringOccurrenceService occurrenceService,
            @Value("${recurring.scheduler.advance-days:3}") int advanceDays) {
        this.recurringExpenseRepository = recurringExpenseRepository;
        this.occurrenceService = occurrenceService;
        this.advanceDays = advanceDays;
    }

    @Scheduled(cron = "${recurring.scheduler.cron:0 0 6 * * *}")
    public void publishUpcomingOccurrences() {
        LocalDate throughDate = LocalDate.now().plusDays(advanceDays);
        Page<RecurringExpense> duePage;
        int pageNumber = 0;
        do {
            duePage = recurringExpenseRepository.findByActiveTrueAndNextDueDateLessThanEqual(
                    throughDate, PageRequest.of(pageNumber++, 100));
            duePage.getContent().forEach(recurring ->
                    occurrenceService.publishDueOccurrence(recurring.getId(), advanceDays));
        } while (duePage.hasNext());
    }
}
