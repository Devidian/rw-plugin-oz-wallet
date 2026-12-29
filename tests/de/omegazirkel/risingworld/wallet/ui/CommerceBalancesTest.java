package de.omegazirkel.risingworld.wallet.ui;

import static org.junit.Assert.assertEquals;
import java.math.BigDecimal;
import java.util.List;
import org.junit.Test;
import de.omegazirkel.risingworld.wallet.WalletCurrency;

public class CommerceBalancesTest {
    private final WalletCurrency gold = new WalletCurrency("GLD", "Gold", null, "Wallet", 1, true);

    @Test public void ordersBothAccountsByRelevantCodeWithoutInspectingAmounts() {
        var silver = new WalletCurrency("AG", "Silver", null, "Wallet", 2, false);
        var copper = new WalletCurrency("CU", "Copper", null, "Wallet", 3, false);
        assertEquals(List.of(silver, gold), CommerceBalances.relevant(List.of(gold, copper, silver),
                List.of("gld", "AG", "GLD", "unknown")));
        assertEquals(List.of(), CommerceBalances.relevant(List.of(gold), List.of()));
    }

    @Test public void wrapsAtFixedSocketWidth() {
        assertEquals(88, CommerceBalances.requiredHeight(3, 208));
        assertEquals(156, CommerceBalances.requiredHeight(4, 208));
        assertEquals(224, CommerceBalances.requiredHeight(3, 64));
    }

    @Test public void preservesZeroAndEveryDigitOfLargeBalances() {
        assertEquals("Gold\n9.007.199.254.740.993,00001 GLD",
                CommerceBalances.tooltip("Gold", "GLD", new BigDecimal("9007199254740993.00001"), true));
        assertEquals("Gold\n0 GLD", CommerceBalances.tooltip("Gold", "GLD", BigDecimal.ZERO, true));
        assertEquals("Gold\n9.223.372.036.854.775.807 GLD", CommerceBalances.tooltip("Gold", "GLD", BigDecimal.valueOf(Long.MAX_VALUE), true));
        assertEquals("Gold\n9,223,372,036,854,775,807 GLD", CommerceBalances.tooltip("Gold", "GLD", BigDecimal.valueOf(Long.MAX_VALUE), false));
    }
}
