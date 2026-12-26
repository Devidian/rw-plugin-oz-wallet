package de.omegazirkel.risingworld.wallet.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import de.omegazirkel.risingworld.Wallet;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.ui.AdvancedButton;
import de.omegazirkel.risingworld.tools.ui.AdvancedButtonFactory;
import de.omegazirkel.risingworld.tools.ui.AssetManager;
import de.omegazirkel.risingworld.tools.ui.BasePluginOverlay;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import de.omegazirkel.risingworld.wallet.WalletCurrency;
import net.risingworld.api.assets.TextureAsset;
import net.risingworld.api.objects.ClientFile;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.MessageBoxButtons;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.UITextField;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.ScaleMode;
import net.risingworld.api.ui.style.Unit;

final class CurrencyEditor extends BasePluginOverlay {
    private final Wallet plugin;
    private final WalletCurrency original;
    private final WalletOverlay parent;
    private final UITextField code;
    private final UITextField name;
    private final OZUIElement preview = new OZUIElement();
    private final UILabel status = new UILabel("");
    private final AdvancedButton defaultButton;
    private String iconKey;
    private byte[] pendingIcon;
    private boolean makeDefault;
    private boolean busy;

    CurrencyEditor(Player player, Wallet plugin, WalletCurrency original, WalletOverlay parent) {
        super(player, null);
        this.plugin = plugin;
        this.original = original;
        this.parent = parent;
        setClickable(true);
        rebuild();
        code = field("code", original == null ? "" : original.getIdentifier(), 14, 32);
        name = field("name", original == null ? "" : original.getName(), 68, 96);
        makeDefault = original != null && original.isDefaultCurrency();
        defaultButton = button("", 16, 120, 330, this::toggleDefault);
        updateDefaultButton();
        iconKey = original == null ? "coin-default" : original.getIconKey();
        preview.setPivot(Pivot.UpperLeft);
        preview.setPosition(16, 180, false);
        preview.setSize(84, 84, false);
        preview.style.backgroundImageScaleMode.set(ScaleMode.ScaleToFit);
        body.addChild(preview);
        showBuiltIn(iconKey);
        int x = 120;
        for (String key : List.of("coin-default", "coin-omega-gold", "coin-omega-silver")) {
            var choice = button("", x, 180, 54, () -> showBuiltIn(key));
            choice.setSize(54, 54, false);
            var image = new OZUIElement();
            image.setPivot(Pivot.UpperLeft);
            image.setPosition(6, 6, false);
            image.setSize(42, 42, false);
            image.style.backgroundImage.set(AssetManager.getIcon(player, key));
            image.style.backgroundImageScaleMode.set(ScaleMode.ScaleToFit);
            choice.addChild(image);
            x += 64;
        }
        button(text("upload"), 120, 242, 314, this::upload);
        status.setPivot(Pivot.UpperLeft);
        status.setPosition(16, 292, false);
        status.style.width.set(94, Unit.Percent);
        status.style.height.set(64, Unit.Pixel);
        status.setTextWrap(true);
        body.addChild(status);
        button(text("save"), 16, 376, 150, this::save);
        button(text("cancel"), 178, 376, 150, this::close);
        if (original != null && !original.isDefaultCurrency()) {
            button(text("delete"), 340, 376, 150, this::confirmDelete);
        }
    }

    @Override protected I18n t() { return I18n.getInstance(Wallet.name); }
    @Override protected String titleText() { return text(original == null ? "create" : "edit"); }
    @Override protected String descriptionText() { return text("limits"); }
    @Override protected String legendText() { return ""; }
    @Override protected float panelWidthPercent() { return 64; }

    private String text(String key) {
        return t().get("tc.wallet.currency." + key, uiPlayer);
    }

    private UITextField field(String label, String value, int y, int limit) {
        var title = new UILabel(text(label));
        title.setPivot(Pivot.UpperLeft);
        title.setPosition(16, y + 8, false);
        title.setSize(110, 30, false);
        body.addChild(title);
        var field = new UITextField(value);
        field.setPivot(Pivot.UpperLeft);
        field.setPosition(130, y, false);
        field.setSize(350, 36, false);
        field.setMaxCharacters(limit);
        field.setBackgroundColor(0x050505C6);
        field.setFontColor(0xFFFFFFFF);
        field.setBorder(1);
        body.addChild(field);
        return field;
    }

    private AdvancedButton button(String label, int x, int y, int width, Runnable action) {
        var button = AdvancedButtonFactory.defaultButton(label, event -> {
            if (active() && !busy) action.run();
        });
        button.setPivot(Pivot.UpperLeft);
        button.setPosition(x, y, false);
        button.setSize(width, 38, false);
        body.addChild(button);
        return button;
    }

    private boolean active() {
        return uiPlayer.isConnected() && uiPlayer.isAdmin() && getParent() == parent
                && uiPlayer.getAttribute("wallet.ui.overlay") == parent;
    }

    private void toggleDefault() {
        if (original != null && original.isDefaultCurrency()) return;
        makeDefault = !makeDefault;
        updateDefaultButton();
    }

    private void updateDefaultButton() {
        defaultButton.setText((makeDefault ? "✓ " : "") + text("makeDefault"));
    }

    private void showBuiltIn(String key) {
        pendingIcon = null;
        iconKey = key;
        preview.style.backgroundImage.set(CurrencyIcons.asset(uiPlayer, key));
        status.setText("");
    }

    private void upload() {
        busy = true;
        try {
            uiPlayer.showFileBrowser(text("upload"), new String[]{"png", "jpg", "jpeg"},
                    CurrencyIcons.MAX_BYTES, event -> {
                        if (!active()) return;
                        if (event.isAborted()) {
                            busy = false;
                            return;
                        }
                        ClientFile file = event.getFile();
                        if (event.isTooLarge() || file == null || !file.isValid() || file.getPlayer() != uiPlayer) {
                            uploadFailed();
                            return;
                        }
                        receive(file);
                    });
        } catch (RuntimeException ex) {
            uploadFailed();
        }
    }

    private void receive(ClientFile file) {
        Path target = CurrencyIcons.directory(plugin).resolve("upload-" + UUID.randomUUID() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            file.upload(target.getParent().toString(), target.getFileName().toString(), false,
                    CurrencyIcons.MAX_BYTES, event -> {
                        try {
                            if (!active()) return;
                            if (!event.isSuccessful()) {
                                uploadFailed();
                                return;
                            }
                            byte[] png = CurrencyIcons.decode(target);
                            preview.style.backgroundImage.set(TextureAsset.load(png));
                            pendingIcon = png;
                            status.setText(text("ready"));
                            busy = false;
                        } catch (IOException | RuntimeException ex) {
                            uploadFailed();
                        } finally {
                            remove(target);
                        }
                    });
        } catch (IOException | RuntimeException ex) {
            remove(target);
            uploadFailed();
        }
    }

    private void uploadFailed() {
        busy = false;
        status.setText(text("invalidIcon"));
    }

    private void save() {
        busy = true;
        code.getCurrentText(uiPlayer, identifier -> name.getCurrentText(uiPlayer, displayName -> {
            if (!active()) return;
            String key = iconKey;
            try {
                if (pendingIcon != null) {
                    key = CurrencyIcons.persist(CurrencyIcons.directory(plugin), pendingIcon);
                }
                if (!plugin.saveCurrency(uiPlayer, original == null ? null : original.getIdentifier(),
                        identifier, displayName, key, makeDefault)) {
                    if (pendingIcon != null) remove(CurrencyIcons.directory(plugin).resolve(key + ".png"));
                    status.setText(text("failed"));
                    return;
                }
                close();
            } catch (IOException | RuntimeException ex) {
                Wallet.logger().error("Cannot save currency: " + ex.getMessage());
                status.setText(text("failed"));
            } finally {
                busy = false;
            }
        }));
    }

    private void confirmDelete() {
        uiPlayer.showMessageBox(MessageBoxButtons.Yes_No, text("delete"),
                text("confirm").replace("PH_CODE", original.getIdentifier()), 0, answer -> {
                    if (!active() || answer == null || answer != 0) return;
                    if (plugin.deleteCurrency(uiPlayer, original.getIdentifier())) close();
                    else status.setText(text("failed"));
                });
    }

    private static void remove(Path target) {
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            Wallet.logger().warn("Cannot remove currency icon file " + target + ": " + ex.getMessage());
        }
    }

    @Override protected void close() {
        parent.finishEditing(this);
    }
}
