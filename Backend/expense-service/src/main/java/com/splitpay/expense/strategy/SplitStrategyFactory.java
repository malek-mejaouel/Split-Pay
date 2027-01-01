package com.splitpay.expense.strategy;

import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Retrouve la strategie correspondant a un type de repartition. */
@Component
public class SplitStrategyFactory {

    private final Map<SplitType, SplitStrategy> strategies = new EnumMap<>(SplitType.class);

    public SplitStrategyFactory(List<SplitStrategy> available) {
        for (SplitStrategy s : available) {
            strategies.put(s.supports(), s);
        }
    }

    public SplitStrategy get(SplitType type) {
        SplitStrategy s = strategies.get(type);
        if (s == null) {
            throw new IllegalStateException("Aucune strategie pour " + type);
        }
        return s;
    }
}
