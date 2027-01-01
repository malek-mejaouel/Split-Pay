package tn.esprit.splitpay.settlement.dto;

import java.util.UUID;

import java.math.BigDecimal;
import java.util.List;

/**
 * Read-only suggestion: who should pay whom so every open debt of the group is cleared with the fewest
 * transfers (at most n - 1 per currency). Nothing is changed; members act on the suggestions themselves.
 */
public record SimplificationResponse(UUID groupId, int openDebtCount, int suggestedTransferCount,
                                     List<MemberBalance> balances, List<SuggestedTransfer> transfers) {

    /** net > 0: the member is owed money; net < 0: the member owes money. */
    public record MemberBalance(UUID memberId, String currency, BigDecimal net) {
    }

    public record SuggestedTransfer(UUID fromUserId, UUID toUserId, BigDecimal amount, String currency) {
    }
}
