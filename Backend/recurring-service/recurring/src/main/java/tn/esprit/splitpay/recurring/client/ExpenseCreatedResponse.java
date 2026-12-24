package tn.esprit.splitpay.recurring.client;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Le expense-service renvoie la dépense complète ; seul son {@code id} est utile ici. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ExpenseCreatedResponse(@JsonAlias("id") String expenseId) {
}
