package de.omegazirkel.risingworld.wallet.ui;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

import de.omegazirkel.risingworld.OZTools;
import de.omegazirkel.risingworld.Wallet;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.ui.ItemSlot;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import de.omegazirkel.risingworld.wallet.WalletCurrency;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.UIElement;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.UIScrollView;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.FlexDirection;
import net.risingworld.api.ui.style.Position;
import net.risingworld.api.ui.style.StyleKeyword;
import net.risingworld.api.ui.style.TextAnchor;
import net.risingworld.api.ui.style.Unit;
import net.risingworld.api.ui.style.Wrap;

/** Anchored above the commerce panel. The panel owns the view's lifetime. */
public final class CommerceBalances extends OZUIElement {
    private static final Set<CommerceBalances> views = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private final Wallet wallet;
    private final Player viewer;
    private final List<String> codes;
    private final String accountId;
    private final I18n translations;
    private static final int SLOT = 64;
    private final String accountTitle;

    public CommerceBalances(Wallet wallet, Player viewer, List<String> codes, String accountId,
            I18n translations, String accountTitle) {
        this.wallet = wallet;
        this.viewer = viewer;
        this.codes = List.copyOf(codes);
        this.accountId = accountId;
        this.translations = translations;
        this.accountTitle = accountTitle;
        style.position.set(Position.Relative);
        style.flexShrink.set(0);
        style.width.set(100, Unit.Percent);
        style.height.set(StyleKeyword.Auto);
        style.flexDirection.set(FlexDirection.Row);
        refresh();
        views.add(this);
    }

    // As in Tools inventory layout, allow at most 1080 logical UI units.
    public UIElement above(UIElement panel) {
        int height = Math.min(1080, viewer.getScreenResolutionY());
        int space = Math.max(0, height - (int) panel.style.height.get());
        int width = viewer.getScreenResolutionX() * height / Math.max(1, viewer.getScreenResolutionY());
        int available = (int) (width * panel.style.width.get() / 100) / (accountId == null ? 1 : 2);
        int needed = requiredHeight(codes.size(), available);
        int viewportHeight = Math.min(needed, Math.max(36, space - 4));
        int offset = Math.max(0, viewportHeight - space / 2);
        if (offset > 0 && height > 0) panel.setPosition(50, 50 + 100f * offset / height, true);

        UIElement anchor = this;
        if (viewportHeight < needed) {
            var viewport = new UIScrollView(UIScrollView.ScrollViewMode.Vertical);
            viewport.setHorizontalScrollerVisibility(UIScrollView.ScrollerVisibility.Hidden);
            viewport.setVerticalScrollerVisibility(UIScrollView.ScrollerVisibility.Auto);
            viewport.style.height.set(viewportHeight, Unit.Pixel);
            viewport.addChild(this);
            anchor = viewport;
        }
        anchor.setPivot(Pivot.UpperLeft);
        anchor.style.position.set(Position.Absolute);
        anchor.style.left.set(0, Unit.Pixel);
        anchor.style.bottom.set(100, Unit.Percent);
        anchor.style.width.set(100, Unit.Percent);
        return anchor;
    }

    static int requiredHeight(int count, int width) {
        int columns = Math.max(1, (width - 4) / (SLOT + 4));
        return 20 + Math.ceilDiv(count, columns) * (SLOT + 4);
    }

    public static void clearViews() {
        views.clear();
    }

    public static void refreshMatching(int playerId, String... accounts) {
        for (var view : List.copyOf(views)) {
            if (view.getParent() == null || view.getParent().getParent() == null || !view.viewer.isConnected()) {
                views.remove(view);
            } else if ((playerId == 0 && accounts.length == 0) || playerId == view.viewer.getDbID()
                    || (view.accountId != null && java.util.Arrays.asList(accounts).contains(view.accountId))) {
                try {
                    view.refresh();
                } catch (RuntimeException ex) {
                    Wallet.logger().warn("Could not refresh commerce balances: " + ex.getMessage());
                }
            }
        }
    }

    static List<WalletCurrency> relevant(List<WalletCurrency> currencies, List<String> codes) {
        var requested = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        requested.addAll(codes);
        return currencies.stream().filter(c -> requested.contains(c.getIdentifier()))
                .sorted(Comparator.comparing(WalletCurrency::getIdentifier)).toList();
    }

    private void refresh() {
        removeAllChilds();
        var result = wallet.listCurrencies();
        if (!result.success) return;
        var currencies = relevant(result.currencies, codes);
        if (currencies.isEmpty()) return;
        var playerGrid = section(translations.get("tc.commerce.balance", viewer), false);
        for (var currency : currencies) {
            var balance = wallet.balance(viewer.getDbID(), currency.getIdentifier());
            if (balance.success) addSlot(playerGrid, currency, balance.balance.getBalance());
        }
        if (accountId == null || accountId.isBlank()) return;
        var system = wallet.systemAccountBalances(accountId);
        if (!system.success) return;
        var accountGrid = section(accountTitle, true);
        for (var currency : currencies) {
            long amount = system.balances.stream()
                    .filter(b -> currency.getIdentifier().equalsIgnoreCase(b.getCurrency().getIdentifier()))
                    .mapToLong(b -> b.getBalance()).findFirst().orElse(0L);
            addSlot(accountGrid, currency, amount);
        }
    }

    private OZUIElement section(String title, boolean right) {
        var column = new OZUIElement();
        column.style.position.set(Position.Relative);
        column.style.width.set(accountId == null ? 100 : 50, Unit.Percent);
        column.style.height.set(StyleKeyword.Auto);
        column.style.flexDirection.set(FlexDirection.Column);
        addChild(column);
        var label = new UILabel(title);
        label.style.position.set(Position.Relative);
        label.style.width.set(100, Unit.Percent);
        label.style.height.set(20, Unit.Pixel);
        label.setFontSize(13);
        label.setTextAlign(right ? TextAnchor.MiddleRight : TextAnchor.MiddleLeft);
        column.addChild(label);
        var grid = new OZUIElement();
        grid.style.position.set(Position.Relative);
        grid.style.width.set(100, Unit.Percent);
        grid.style.height.set(StyleKeyword.Auto);
        grid.style.flexDirection.set(right ? FlexDirection.RowReverse : FlexDirection.Row);
        grid.style.flexWrap.set(Wrap.Wrap);
        column.addChild(grid);
        return grid;
    }

    private void addSlot(OZUIElement grid, WalletCurrency currency, long amount) {
        boolean german = "de".equalsIgnoreCase(OZTools.getPlayerLanguage(viewer));
        var slot = new ItemSlot(SLOT, SLOT);
        slot.style.position.set(Position.Relative);
        slot.style.flexShrink.set(0);
        slot.setMargin(2);
        grid.addChild(slot);
        String key = "tc.commerce.names." + currency.getName();
        String translated = translations.get(key, viewer);
        String name = key.equals(translated) ? currency.getName() : translated;
        slot.showCustom(CurrencyIcons.asset(viewer, currency.getIconKey()),
                WalletCurrencyHud.compactAmount(amount, german), tooltip(name, currency.getIdentifier(), BigDecimal.valueOf(amount), german));
    }

    static String tooltip(String name, String code, BigDecimal amount, boolean german) {
        var format = NumberFormat.getNumberInstance(german ? Locale.GERMANY : Locale.US);
        format.setMaximumFractionDigits(Math.max(0, amount.scale()));
        return name + "\n" + format.format(amount) + " " + code;
    }
}
