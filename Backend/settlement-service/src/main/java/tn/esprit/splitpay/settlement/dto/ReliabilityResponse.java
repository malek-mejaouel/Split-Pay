package tn.esprit.splitpay.settlement.dto;

import java.math.BigDecimal;
import java.util.List;

/** Read-only statistic computed by a query; nothing is stored. */
public record ReliabilityResponse(Long groupId, List<MemberReliability> members) {

    /**
     * score = onTimeCount / settledCount * 100 (one decimal), null when the member has no settled debt yet.
     */
    public record MemberReliability(Long memberId, long settledCount, long onTimeCount, BigDecimal score) {
    }
}
