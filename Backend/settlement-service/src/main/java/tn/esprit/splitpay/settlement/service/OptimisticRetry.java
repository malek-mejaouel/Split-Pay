package tn.esprit.splitpay.settlement.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/** @Version conflict on a debt: retry once, else the exception handler returns 409. */
@Slf4j
@Component
public class OptimisticRetry {

    public <T> T run(Supplier<T> action) {
        try {
            return action.get();
        } catch (ObjectOptimisticLockingFailureException first) {
            log.info("Optimistic lock conflict, retrying once: {}", first.getMessage());
            return action.get();
        }
    }
}
