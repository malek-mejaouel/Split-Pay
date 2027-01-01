package com.splitpay.expense.strategy;

import com.splitpay.expense.exception.InvalidSplitException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SplitStrategyTest {

    private final EqualSplitStrategy equal = new EqualSplitStrategy();
    private final PercentageSplitStrategy percentage = new PercentageSplitStrategy();
    private final CustomSplitStrategy custom = new CustomSplitStrategy();

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static UUID uuid(long id) {
        return new UUID(0L, id);
    }

    private static ParticipantInput member(long id) {
        return new ParticipantInput(uuid(id), null, null, null);
    }

    private static ParticipantInput pct(long id, String percentage) {
        return new ParticipantInput(uuid(id), bd(percentage), null, null);
    }

    private static ParticipantInput amount(long id, String amount) {
        return new ParticipantInput(uuid(id), null, bd(amount), null);
    }

    private static String amounts(List<ShareAllocation> shares) {
        StringBuilder sb = new StringBuilder();
        for (ShareAllocation s : shares) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(s.amountDue().toPlainString());
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- EQUAL

    @Test
    void equal_120DtEntreQuatreMembres_donne30Chacun() {
        List<ShareAllocation> r = equal.allocate(bd("120"), List.of(member(1), member(2), member(3), member(4)));
        assertEquals("30.00,30.00,30.00,30.00", amounts(r));
    }

    @Test
    void equal_100DtEntreTrois_distribueLeCentimeRestantAuPremier() {
        List<ShareAllocation> r = equal.allocate(bd("100.00"), List.of(member(1), member(2), member(3)));
        assertEquals("33.34,33.33,33.33", amounts(r));
    }

    @Test
    void equal_laSommeDesPartsEstToujoursEgaleAuTotal() {
        BigDecimal total = bd("10.01");
        List<ShareAllocation> r = equal.allocate(total, List.of(member(1), member(2), member(3), member(4), member(5), member(6), member(7)));
        BigDecimal sum = BigDecimal.ZERO;
        for (ShareAllocation s : r) {
            sum = sum.add(s.amountDue());
        }
        assertEquals(0, total.compareTo(sum));
    }

    @Test
    void equal_membreEnDouble_refuse() {
        assertThrows(InvalidSplitException.class,
                () -> equal.allocate(bd("50"), List.of(member(1), member(1))));
    }

    @Test
    void equal_aucunParticipant_refuse() {
        assertThrows(InvalidSplitException.class, () -> equal.allocate(bd("50"), List.of()));
    }

    @Test
    void equal_montantNul_refuse() {
        assertThrows(InvalidSplitException.class, () -> equal.allocate(bd("0"), List.of(member(1))));
    }

    @Test
    void equal_troisDecimales_refuse() {
        assertThrows(InvalidSplitException.class, () -> equal.allocate(bd("10.005"), List.of(member(1))));
    }

    // ---------------------------------------------------------------- PERCENTAGE

    @Test
    void percentage_exempleDuCahierDesCharges_50_25_15_10() {
        List<ShareAllocation> r = percentage.allocate(bd("120"),
                List.of(pct(1, "50"), pct(2, "25"), pct(3, "15"), pct(4, "10")));
        assertEquals("60.00,30.00,18.00,12.00", amounts(r));
    }

    @Test
    void percentage_arrondi_plusFortResteRecoitLeCentime() {
        List<ShareAllocation> r = percentage.allocate(bd("10.00"),
                List.of(pct(1, "33.33"), pct(2, "33.33"), pct(3, "33.34")));
        assertEquals("3.33,3.33,3.34", amounts(r));
    }

    @Test
    void percentage_sommeDifferenteDe100_refuse() {
        assertThrows(InvalidSplitException.class,
                () -> percentage.allocate(bd("120"), List.of(pct(1, "50"), pct(2, "40"))));
    }

    @Test
    void percentage_pourcentageManquant_refuse() {
        assertThrows(InvalidSplitException.class,
                () -> percentage.allocate(bd("120"), List.of(pct(1, "100"), member(2))));
    }

    @Test
    void percentage_validateShares_refuseSiPourcentagesIncoherents() {
        List<ShareAllocation> shares = List.of(
                new ShareAllocation(uuid(1), bd("60.00"), bd("50.00"), null),
                new ShareAllocation(uuid(2), bd("60.00"), bd("40.00"), null));
        assertThrows(InvalidSplitException.class, () -> percentage.validateShares(bd("120"), shares));
    }

    // ---------------------------------------------------------------- EXACT (custom)

    @Test
    void custom_montantsCoherents_acceptes() {
        List<ShareAllocation> r = custom.allocate(bd("120"),
                List.of(amount(1, "70"), amount(2, "30.50"), amount(3, "19.50")));
        assertEquals("70.00,30.50,19.50", amounts(r));
    }

    @Test
    void custom_sommeDifferenteDuTotal_refuse() {
        assertThrows(InvalidSplitException.class,
                () -> custom.allocate(bd("120"), List.of(amount(1, "70"), amount(2, "40"))));
    }

    @Test
    void custom_montantNegatifOuNul_refuse() {
        assertThrows(InvalidSplitException.class,
                () -> custom.allocate(bd("120"), List.of(amount(1, "120"), amount(2, "0"))));
    }

    @Test
    void custom_validateShares_refuseSiSommeIncorrecte() {
        List<ShareAllocation> shares = List.of(
                new ShareAllocation(uuid(1), bd("50.00"), null, null),
                new ShareAllocation(uuid(2), bd("50.00"), null, null));
        assertThrows(InvalidSplitException.class, () -> custom.validateShares(bd("120"), shares));
    }

    @Test
    void factory_retrouveLaBonneStrategie() {
        SplitStrategyFactory factory = new SplitStrategyFactory(List.of(equal, percentage, custom));
        assertEquals(equal, factory.get(SplitType.EQUAL));
        assertEquals(percentage, factory.get(SplitType.PERCENTAGE));
        assertEquals(custom, factory.get(SplitType.EXACT));
    }
}
