package tn.esprit.splitpay.recurring.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.stereotype.Service;

@Service
public class ResilientExpenseGateway {
    private final ExpenseClient expenseClient;

    public ResilientExpenseGateway(ExpenseClient expenseClient) {
        this.expenseClient = expenseClient;
    }

    @CircuitBreaker(name = "expenseClient", fallbackMethod = "createExpenseFallback")
    public ExpenseCreatedResponse createExpense(ExpenseRequest request, String jwtToken) {
        String authorization = jwtToken == null ? null : "Bearer " + jwtToken;
        return expenseClient.createExpense(authorization, request);
    }

    private ExpenseCreatedResponse createExpenseFallback(
            ExpenseRequest request, String jwtToken, Throwable cause) {
        throw new ExpenseClientException("Échec de l'appel au service des dépenses", cause);
    }
}
