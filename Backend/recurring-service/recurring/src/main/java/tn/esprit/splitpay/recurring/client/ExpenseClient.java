package tn.esprit.splitpay.recurring.client;

import org.springframework.http.HttpHeaders;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "EXPENSE-SERVICE", fallback = ExpenseClientFallback.class)
public interface ExpenseClient {
    @PostMapping("/api/expenses")
    ExpenseCreatedResponse createExpense(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody ExpenseRequest request);
}
