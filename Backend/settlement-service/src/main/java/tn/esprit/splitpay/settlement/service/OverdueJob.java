package tn.esprit.splitpay.settlement.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rule 4: daily job marking PENDING / PARTIALLY_PAID debts past their due date as OVERDUE. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OverdueJob {

    private final DebtService debtService;

    @Scheduled(cron = "${settlement.overdue-cron:0 0 1 * * *}")
    public void run() {
        int count = debtService.markOverdueDebts();
        if (count > 0) {
            log.info("Marked {} debt(s) OVERDUE", count);
        }
    }
}
