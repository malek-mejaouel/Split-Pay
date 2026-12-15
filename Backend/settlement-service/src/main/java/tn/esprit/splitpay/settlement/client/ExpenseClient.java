package tn.esprit.splitpay.settlement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "expense-service", url = "${clients.expense.url:}", configuration = FeignConfig.class)
public interface ExpenseClient {

    @GetMapping("/api/expenses/{id}")
    ExpenseDto getExpenseWithShares(@PathVariable("id") String id);
}
