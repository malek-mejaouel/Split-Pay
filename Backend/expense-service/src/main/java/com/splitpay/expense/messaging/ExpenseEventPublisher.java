package com.splitpay.expense.messaging;

import com.splitpay.expense.config.RabbitConfig;
import com.splitpay.expense.domain.Expense;
import com.splitpay.expense.domain.ExpenseShare;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Publie les evenements metier sur {@code splitpay.events}, dans l'enveloppe commune, APRES le commit de la transaction : on n'annonce jamais une depense
 * qui n'a pas ete enregistree. Si RabbitMQ est indisponible, l'erreur est journalisee sans annuler la depense.
 */
@Component
public class ExpenseEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ExpenseEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;

    public ExpenseEventPublisher(RabbitTemplate rabbitTemplate,
                                 @Value("${app.rabbit.events-exchange:splitpay.events}") String exchange) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
    }

    public void publishExpenseCreated(Expense e) {
        ExpenseCreatedEvent event = new ExpenseCreatedEvent(
                e.getId(), e.getGroupId(), e.getPayerId(), e.getTitle(), e.getAmount(),
                e.getCategory(), e.getExpenseDate(),
                e.getRecurringId(), e.getOccurrenceId(), e.isPaidFromWallet());
        sendAfterCommit(RabbitConfig.RK_EXPENSE_CREATED, event);
    }

    public void publishExpenseUpdated(Expense e, BigDecimal previousAmount, String previousCategory,
                                      LocalDate previousExpenseDate) {
        sendAfterCommit(RabbitConfig.RK_EXPENSE_UPDATED, new ExpenseUpdatedEvent(
                e.getId(), e.getGroupId(), e.getAmount(), e.getCategory(), e.getExpenseDate(),
                previousAmount, previousCategory, previousExpenseDate,
                e.getPayerId(), e.getTitle(), e.getRecurringId(), e.isPaidFromWallet()));
    }

    public void publishExpenseCancelled(Expense e) {
        sendAfterCommit(RabbitConfig.RK_EXPENSE_CANCELLED, new ExpenseCancelledEvent(
                e.getId(), e.getGroupId(), e.getAmount(), e.getCategory(), e.getExpenseDate(),
                e.getTitle()));
    }

    public void publishSplitConfirmed(Expense e) {
        List<ExpenseSplitConfirmedEvent.Share> shares = e.getShares().stream()
                .map((ExpenseShare s) -> new ExpenseSplitConfirmedEvent.Share(s.getMemberId(), s.getAmountDue()))
                .toList();
        ExpenseSplitConfirmedEvent event = new ExpenseSplitConfirmedEvent(
                e.getId(), e.getGroupId(), e.getPayerId(), e.getTitle(), e.getAmount(),
                e.getCategory(), e.getExpenseDate(), shares);
        sendAfterCommit(RabbitConfig.RK_EXPENSE_SPLIT_CONFIRMED, event);
    }

    private void sendAfterCommit(String routingKey, Object data) {
        EventEnvelope<Object> event = EventEnvelope.of(routingKey, data);
        Runnable send = () -> {
            try {
                rabbitTemplate.convertAndSend(exchange, routingKey, event);
                log.info("Evenement publie : {} -> {}", routingKey, event);
            } catch (Exception ex) {
                log.error("RabbitMQ indisponible, evenement {} non publie : {}", routingKey, ex.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
