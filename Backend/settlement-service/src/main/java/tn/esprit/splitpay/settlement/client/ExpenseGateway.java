package tn.esprit.splitpay.settlement.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.settlement.exception.RemoteNotFoundException;
import tn.esprit.splitpay.settlement.exception.ServiceUnavailableException;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExpenseGateway {

    private final ExpenseClient expenseClient;

    @CircuitBreaker(name = "expense", fallbackMethod = "expenseUnavailable")
    public ExpenseDto getExpenseWithShares(String expenseId) {
        return expenseClient.getExpenseWithShares(expenseId);
    }

    private ExpenseDto expenseUnavailable(String expenseId, Throwable t) {
        if (t instanceof RemoteNotFoundException e) {
            throw e;
        }
        log.warn("Expense unavailable while fetching expense {}: {}", expenseId, t.toString());
        throw new ServiceUnavailableException("Expense service unavailable");
    }
}
