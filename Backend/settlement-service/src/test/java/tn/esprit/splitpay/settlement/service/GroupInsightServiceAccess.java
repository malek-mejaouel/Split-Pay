package tn.esprit.splitpay.settlement.service;

import tn.esprit.splitpay.settlement.dto.SimplificationResponse.SuggestedTransfer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Test helper: exposes the package-private greedy algorithm. */
public final class GroupInsightServiceAccess {

    private GroupInsightServiceAccess() {
    }

    public static List<SuggestedTransfer> greedy(Map<UUID, BigDecimal> net) {
        return GroupInsightService.greedyMatch(net, "TND");
    }
}
