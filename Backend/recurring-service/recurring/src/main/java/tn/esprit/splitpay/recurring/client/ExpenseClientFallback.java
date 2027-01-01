package tn.esprit.splitpay.recurring.client;

import org.springframework.stereotype.Component;

@Component
public class ExpenseClientFallback implements ExpenseClient {
    @Override
    public ExpenseCreatedResponse createExpense(String authorization, ExpenseRequest request) {
        throw new ExpenseClientException("Le service des dépenses est indisponible");
    }
}
