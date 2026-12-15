package tn.esprit.splitpay.settlement.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.settlement.dto.ReliabilityResponse;
import tn.esprit.splitpay.settlement.dto.ReliabilityResponse.MemberReliability;
import tn.esprit.splitpay.settlement.dto.SimplificationResponse;
import tn.esprit.splitpay.settlement.dto.SimplificationResponse.MemberBalance;
import tn.esprit.splitpay.settlement.dto.SimplificationResponse.SuggestedTransfer;
import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.entity.DebtStatus;
import tn.esprit.splitpay.settlement.exception.ForbiddenActionException;
import tn.esprit.splitpay.settlement.repository.DebtRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Phase 11, read-only features: group simplification and reliability score.
 * Neither changes any data; both are computed on demand.
 */
@Service
@RequiredArgsConstructor
public class GroupInsightService {

    private static final Set<DebtStatus> OPEN =
            EnumSet.of(DebtStatus.PENDING, DebtStatus.PARTIALLY_PAID, DebtStatus.OVERDUE);

    private final DebtRepository debtRepository;

    // ---------------------------------------------------------------- simplification

    /**
     * Net balance of each member over the open debts, then a greedy match of the largest debtor with
     * the largest creditor. Gives at most n - 1 transfers per currency. Suggestions only.
     */
    @Transactional(readOnly = true)
    public SimplificationResponse simplify(Long userId, Long groupId) {
        requireParticipant(userId, groupId);
        List<Debt> open = debtRepository.findByGroupIdAndStatusIn(groupId, OPEN);

        // currency -> member -> net (positive = is owed)
        Map<String, Map<Long, BigDecimal>> nets = new TreeMap<>();
        for (Debt d : open) {
            Map<Long, BigDecimal> net = nets.computeIfAbsent(d.getCurrency(), c -> new TreeMap<>());
            net.merge(d.getCreditorId(), d.getRemainingAmount(), BigDecimal::add);
            net.merge(d.getDebtorId(), d.getRemainingAmount().negate(), BigDecimal::add);
        }

        List<MemberBalance> balances = new ArrayList<>();
        List<SuggestedTransfer> transfers = new ArrayList<>();
        nets.forEach((currency, net) -> {
            net.forEach((member, amount) -> balances.add(new MemberBalance(member, currency, amount)));
            transfers.addAll(greedyMatch(net, currency));
        });
        return new SimplificationResponse(groupId, open.size(), transfers.size(), balances, transfers);
    }

    /** Largest amount first; ties broken by member id so the answer is stable. */
    static List<SuggestedTransfer> greedyMatch(Map<Long, BigDecimal> net, String currency) {
        Comparator<Map.Entry<Long, BigDecimal>> largestFirst = Comparator
                .<Map.Entry<Long, BigDecimal>, BigDecimal>comparing(Map.Entry::getValue).reversed()
                .thenComparing(Map.Entry::getKey);
        PriorityQueue<Map.Entry<Long, BigDecimal>> creditors = new PriorityQueue<>(largestFirst);
        PriorityQueue<Map.Entry<Long, BigDecimal>> debtors = new PriorityQueue<>(largestFirst);
        net.forEach((member, amount) -> {
            if (amount.signum() > 0) {
                creditors.add(new AbstractMap.SimpleEntry<>(member, amount));
            } else if (amount.signum() < 0) {
                debtors.add(new AbstractMap.SimpleEntry<>(member, amount.negate()));
            }
        });

        List<SuggestedTransfer> transfers = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            Map.Entry<Long, BigDecimal> c = creditors.poll();
            Map.Entry<Long, BigDecimal> d = debtors.poll();
            BigDecimal amount = c.getValue().min(d.getValue());
            transfers.add(new SuggestedTransfer(d.getKey(), c.getKey(), amount, currency));
            BigDecimal cLeft = c.getValue().subtract(amount);
            BigDecimal dLeft = d.getValue().subtract(amount);
            if (cLeft.signum() > 0) {
                creditors.add(new AbstractMap.SimpleEntry<>(c.getKey(), cLeft));
            }
            if (dLeft.signum() > 0) {
                debtors.add(new AbstractMap.SimpleEntry<>(d.getKey(), dLeft));
            }
        }
        return transfers;
    }

    // ---------------------------------------------------------------- reliability

    /** Share of each member's SETTLED debts that were settled on or before the due date. */
    @Transactional(readOnly = true)
    public ReliabilityResponse reliability(Long userId, Long groupId) {
        requireParticipant(userId, groupId);
        List<MemberReliability> members = debtRepository.settledStatsByDebtor(groupId).stream()
                .map(row -> {
                    long settled = ((Number) row[1]).longValue();
                    long onTime = row[2] == null ? 0 : ((Number) row[2]).longValue();
                    BigDecimal score = settled == 0 ? null
                            : BigDecimal.valueOf(onTime * 100L).divide(BigDecimal.valueOf(settled), 1, RoundingMode.HALF_UP);
                    return new MemberReliability(((Number) row[0]).longValue(), settled, onTime, score);
                })
                .sorted(Comparator.comparing(MemberReliability::memberId))
                .toList();
        return new ReliabilityResponse(groupId, members);
    }

    private void requireParticipant(Long userId, Long groupId) {
        if (!debtRepository.isParticipant(groupId, userId)) {
            throw new ForbiddenActionException("Only members with debts in group " + groupId + " can see this");
        }
    }
}
