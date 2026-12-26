package de.omegazirkel.risingworld.wallet.ui;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import de.omegazirkel.risingworld.Wallet;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.ui.AdvancedButton;
import de.omegazirkel.risingworld.tools.ui.AdvancedButtonFactory;
import de.omegazirkel.risingworld.tools.ui.BasePluginOverlay;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import de.omegazirkel.risingworld.wallet.PluginGUI;
import de.omegazirkel.risingworld.wallet.WalletCurrency;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.UIScrollView;
import net.risingworld.api.ui.UIScrollView.ScrollViewMode;
import net.risingworld.api.ui.UITarget;
import net.risingworld.api.ui.style.FlexDirection;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.Position;
import net.risingworld.api.ui.style.ScaleMode;
import net.risingworld.api.ui.style.TextAnchor;
import net.risingworld.api.ui.style.Unit;

/** The empty identifier represents a dynamic default. Explicit selections always return their code. */
public final class CurrencySelector extends BasePluginOverlay {
    private static final String ATTRIBUTE = "wallet.ui.currencySelector";
    private final Consumer<String> selected;
    private final Runnable cancelled;

    public static boolean open(Player player, String current, boolean allowDefault,
            Consumer<String> selected, Runnable cancelled) {
        if (player == null || !player.isConnected() || selected == null || player.hasAttribute(ATTRIBUTE)) {
            return false;
        }
        var result = PluginGUI.getInstance().currencies();
        if (!result.success || result.currencies.isEmpty()) return false;
        var selector = new CurrencySelector(player, result.currencies, current, allowDefault, selected, cancelled);
        player.setAttribute(ATTRIBUTE, selector);
        player.addUIElement(selector, UITarget.Modal);
        return true;
    }

    public static void close(Player player) {
        if (player.getAttribute(ATTRIBUTE) instanceof CurrencySelector selector) {
            selector.detach();
        }
    }

    private CurrencySelector(Player player, List<WalletCurrency> currencies, String current,
            boolean allowDefault, Consumer<String> selected, Runnable cancelled) {
        super(player, null);
        // Modal siblings otherwise share the native flex layout and split the screen.
        style.position.set(Position.Absolute);
        style.left.set(0, Unit.Pixel);
        style.top.set(0, Unit.Pixel);
        setClickable(true);
        this.selected = selected;
        this.cancelled = cancelled;
        rebuild();
        String selection = current == null || current.isBlank() ? "" : current;
        if (allowDefault) {
            var dynamic = AdvancedButtonFactory.defaultButton(t().get("tc.wallet.currency.dynamic", player),
                    event -> choose(""));
            dynamic.setPivot(Pivot.UpperLeft);
            dynamic.setPosition(12, 8, false);
            dynamic.setSize(300, 36, false);
            if (selection.isEmpty()) highlight(dynamic);
            body.addChild(dynamic);
        }
        body.addChild(tiles(player, currencies, selection, 52, currency -> choose(currency.getIdentifier())));
        var cancel = AdvancedButtonFactory.cancel(t().get("tc.wallet.currency.cancel", player), event -> close());
        cancel.setPivot(Pivot.UpperLeft);
        cancel.setPosition(24, 570, false);
        cancel.setSize(160, 36, false);
        panel.addChild(cancel);
    }

    @Override protected I18n t() { return I18n.getInstance(Wallet.name); }
    @Override protected String titleText() { return t().get("tc.wallet.currency.select", uiPlayer); }
    @Override protected String descriptionText() { return ""; }
    @Override protected String legendText() { return ""; }

    private void choose(String code) {
        if (!detach()) return;
        var result = PluginGUI.getInstance().currencies();
        if (result.success && result.currencies.stream().anyMatch(c -> code.isEmpty()
                ? c.isDefaultCurrency() : c.getIdentifier().equals(code))) {
            selected.accept(code);
        } else if (cancelled != null) {
            cancelled.run();
        }
    }

    @Override protected void close() {
        if (detach() && cancelled != null) cancelled.run();
    }

    private boolean detach() {
        if (uiPlayer.getAttribute(ATTRIBUTE) != this) return false;
        uiPlayer.deleteAttribute(ATTRIBUTE);
        uiPlayer.removeUIElement(this);
        return true;
    }

    static UIScrollView tiles(Player player, List<WalletCurrency> currencies, String selection, int top,
            Consumer<WalletCurrency> action) {
        var scroll = new UIScrollView(ScrollViewMode.Vertical);
        scroll.setPivot(Pivot.UpperLeft);
        scroll.setPosition(0, top, false);
        scroll.style.width.set(100, Unit.Percent);
        scroll.style.height.set(438 - top, Unit.Pixel);
        scroll.setMouseWheelScrollSize(32);
        var list = new OZUIElement();
        list.style.width.set(100, Unit.Percent);
        list.style.height.set(((currencies.size() + 1) / 2) * 108, Unit.Pixel);
        list.style.flexDirection.set(FlexDirection.Column);
        scroll.addChild(list);
        for (int i = 0; i < currencies.size(); i += 2) {
            var row = new OZUIElement();
            row.style.width.set(100, Unit.Percent);
            row.style.height.set(108, Unit.Pixel);
            row.style.flexDirection.set(FlexDirection.Row);
            list.addChild(row);
            for (int j = i; j < Math.min(i + 2, currencies.size()); j++) {
                var currency = currencies.get(j);
                var tile = AdvancedButtonFactory.defaultButton("", event -> action.accept(currency));
                tile.setPivot(Pivot.UpperLeft);
                tile.style.width.set(48, Unit.Percent);
                tile.style.height.set(96, Unit.Pixel);
                tile.setMargin(4);
                if (Objects.equals(selection, currency.getIdentifier())) highlight(tile);
                var icon = new OZUIElement();
                icon.setPivot(Pivot.UpperLeft);
                icon.setPosition(12, 16, false);
                icon.setSize(64, 64, false);
                icon.style.backgroundImage.set(CurrencyIcons.asset(player, currency.getIconKey()));
                icon.style.backgroundImageScaleMode.set(ScaleMode.ScaleToFit);
                tile.addChild(icon);
                String label = currency.getName() + "\n" + currency.getIdentifier();
                if (currency.isDefaultCurrency()) {
                    label += " " + I18n.getInstance(Wallet.name).get("tc.wallet.default.currency.hint", player);
                }
                var text = new UILabel(label);
                text.setPivot(Pivot.UpperLeft);
                text.setPosition(90, 8, false);
                text.style.right.set(8, Unit.Pixel);
                text.style.height.set(80, Unit.Pixel);
                text.setTextAlign(TextAnchor.MiddleLeft);
                text.setTextWrap(true);
                text.setFontSize(16);
                tile.addChild(text);
                tile.setTextTooltip(label);
                row.addChild(tile);
            }
        }
        return scroll;
    }

    private static void highlight(AdvancedButton button) {
        button.setBorder(2);
        button.setBorderColor(0xF2BF3FFF);
        button.setBackgroundColor(0x62471AEF);
    }
}
