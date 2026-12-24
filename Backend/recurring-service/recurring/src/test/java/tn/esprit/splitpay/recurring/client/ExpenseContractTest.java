package tn.esprit.splitpay.recurring.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.SplitType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Contrat REST avec le expense-service : champs obligatoires envoyés, identifiant relu. */
class ExpenseContractTest {

    @Test
    void sendsEveryFieldRequiredByTheExpenseService() {
        ExpenseRequest request = ExpenseRequest.from(recurring(SplitType.PERCENT), occurrence(new BigDecimal("30.00")));

        assertNotNull(request.groupId());
        assertNotNull(request.payerId());
        assertEquals("Loyer", request.title());
        assertEquals("recurring", request.category());
        assertEquals(LocalDate.of(2026, 12, 1), request.expenseDate());
        assertEquals(new BigDecimal("30.00"), request.amount());
        assertEquals("PERCENTAGE", request.splitType());
        assertNotNull(request.recurringId());
        assertNotNull(request.occurrenceId());
    }

    @Test
    void usesTheAmountOfTheRuleWhenTheOccurrenceHasNone() {
        ExpenseRequest request = ExpenseRequest.from(recurring(SplitType.EQUAL), occurrence(null));

        assertEquals(new BigDecimal("25.00"), request.amount());
        assertEquals("EQUAL", request.splitType());
    }

    @Test
    void readsTheIdReturnedByTheExpenseService() throws Exception {
        ExpenseCreatedResponse response = new ObjectMapper()
                .readValue("{\"id\": 12, \"title\": \"Loyer\", \"shares\": []}", ExpenseCreatedResponse.class);

        assertEquals("12", response.expenseId());
    }

    private static RecurringExpense recurring(SplitType splitType) {
        RecurringExpense recurring = new RecurringExpense();
        recurring.setId(UUID.randomUUID());
        recurring.setGroupId(UUID.randomUUID());
        recurring.setPayerId(UUID.randomUUID());
        recurring.setTitle("Loyer");
        recurring.setAmount(new BigDecimal("25.00"));
        recurring.setSplitType(splitType);
        return recurring;
    }

    private static RecurringOccurrence occurrence(BigDecimal amount) {
        RecurringOccurrence occurrence = new RecurringOccurrence();
        occurrence.setId(UUID.randomUUID());
        occurrence.setScheduledDate(LocalDate.of(2026, 12, 1));
        occurrence.setAmount(amount);
        return occurrence;
    }
}
