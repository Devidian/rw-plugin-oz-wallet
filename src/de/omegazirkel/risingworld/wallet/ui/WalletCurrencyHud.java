package de.omegazirkel.risingworld.wallet.ui;

import java.util.List;

import de.omegazirkel.risingworld.OZTools;
import de.omegazirkel.risingworld.tools.ui.ItemSlot;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import de.omegazirkel.risingworld.wallet.WalletBalance;
import de.omegazirkel.risingworld.wallet.WalletCurrency;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.style.Font;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.TextAnchor;
import net.risingworld.api.ui.style.Unit;

public class WalletCurrencyHud extends OZUIElement {
    public static final String ATTRIBUTE_KEY = "wallet.ui.currencyHud";
    private static final int COLUMNS = 3;
    public static final int MAX_CURRENCIES = COLUMNS * 2;
    private static final int CELL_WIDTH = 88;
    private static final int ROW_HEIGHT = 84;
    private static final int ICON_SIZE = 72;
    private static final String[] SUFFIXES = {"", "k", "M", "G", "T", "P", "E"};

    private final OZUIElement grid = new OZUIElement();
    private final UILabel title;
    private final Player player;

    public WalletCurrencyHud(Player player, String titleText, List<WalletBalance> balances) {
        this.player = player;
        setPivot(Pivot.UpperLeft);
        style.width.set(280, Unit.Pixel);
        setBorder(1);

        title = new UILabel(titleText);
        title.setPivot(Pivot.UpperLeft);
        title.setPosition(18, 12, false);
        title.setSize(244, 26, false);
        title.setFont(Font.DefaultBold);
        title.setFontSize(20);
        title.setTextAlign(TextAnchor.MiddleLeft);
        title.setTextWrap(false);
        addChild(title);

        grid.setPivot(Pivot.UpperLeft);
        grid.setAbsolute();
        grid.setPosition(16, 44, false);
        addChild(grid);
        update(balances);
    }

    public static Runnable registerThemeListener(Runnable listener) {
        return WalletTheme.registerChangeListener(listener);
    }

    public void refreshTheme() {
        WalletTheme.applyBackground(this, "wallet.hud.background", 0x000000BC);
        setBorderColor(WalletTheme.color("wallet.hud.border", 0xF2BF3F6B));
        title.setFontColor(WalletTheme.color("wallet.hud.title", 0xFFFFFFFF));
        // ItemSlot owns its frame and texture. Applying a theme background here clears the icon.
    }

    public void update(List<WalletBalance> balances) {
        grid.removeAllChilds();
        int count = balances == null ? 0 : Math.min(MAX_CURRENCIES, balances.size());
        int height = count == 0 ? 24 : Math.ceilDiv(count, COLUMNS) * ROW_HEIGHT;
        style.height.set(54 + height, Unit.Pixel);
        grid.setSize(CELL_WIDTH * (COLUMNS - 1) + ICON_SIZE, height, false);
        if (count == 0) {
            UILabel empty = new UILabel("-");
            empty.setSize(100, 100, true);
            empty.setTextAlign(TextAnchor.MiddleLeft);
            grid.addChild(empty);
        } else {
            boolean german = "de".equalsIgnoreCase(OZTools.getPlayerLanguage(player));
            for (int i = 0; i < count; i++) {
                WalletBalance balance = balances.get(i);
                int x = i % COLUMNS * CELL_WIDTH;
                int y = i / COLUMNS * ROW_HEIGHT;
                ItemSlot slot = new ItemSlot(ICON_SIZE, ICON_SIZE);
                slot.setPivot(Pivot.UpperLeft);
                slot.setPosition(x, y, false);
                grid.addChild(slot);
                slot.showCustom(CurrencyIcons.asset(player, balance.getCurrency().getIconKey()),
                        compactAmount(balance.getBalance(), german), tooltip(balance));
            }
        }
        updateStyle();
        grid.updateStyle();
        refreshTheme();
    }

    public void update(WalletCurrency currency, long amount) {
        update(List.of(new WalletBalance(0, currency, amount, 0L)));
    }

    static String tooltip(WalletBalance balance) {
        WalletCurrency currency = balance.getCurrency();
        return "<b><u>" + currency.getName() + "</u></b>\n"
                + balance.getBalance() + " " + currency.getIdentifier();
    }

    // Truncate the preview so it never promises more than the available balance.
    static String compactAmount(long amount, boolean german) {
        if (amount <= 10_000) return Long.toString(amount);
        int unit = 0;
        long divisor = 1;
        while (amount / divisor >= 1000) {
            divisor *= 1000;
            unit++;
        }
        long tenth = amount % divisor / (divisor / 10);
        return (amount / divisor) + (tenth == 0 ? "" : (german ? "," : ".") + tenth) + SUFFIXES[unit];
    }
}
