package de.omegazirkel.risingworld.wallet.ui;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import de.omegazirkel.risingworld.wallet.WalletBalance;
import de.omegazirkel.risingworld.wallet.WalletCurrency;

public class WalletCurrencyHudTest {
    @Test public void onlyShortensValuesAboveTenThousand() {
        assertEquals("0", WalletCurrencyHud.compactAmount(0, true));
        assertEquals("1000", WalletCurrencyHud.compactAmount(1000, true));
        assertEquals("10000", WalletCurrencyHud.compactAmount(10000, true));
        assertEquals("10k", WalletCurrencyHud.compactAmount(10001, true));
        assertEquals("555,4k", WalletCurrencyHud.compactAmount(555493, true));
        assertEquals("999.9k", WalletCurrencyHud.compactAmount(999999, false));
        assertEquals("1M", WalletCurrencyHud.compactAmount(1000000, false));
        assertEquals("9.2E", WalletCurrencyHud.compactAmount(Long.MAX_VALUE, false));
    }

    @Test public void tooltipPreservesEveryDigitAndBothIdentifiers() {
        var coin = new WalletCurrency("OZC", "Omega Zirkel Coin", "coin-default", "Wallet", 1, true);
        assertEquals("<b><u>Omega Zirkel Coin</u></b>\n555493 OZC",
                WalletCurrencyHud.tooltip(new WalletBalance(1, coin, 555493, 0)));
    }
}
