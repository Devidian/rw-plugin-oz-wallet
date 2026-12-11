package de.omegazirkel.risingworld.wallet.ui;

import static org.junit.Assert.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import de.omegazirkel.risingworld.OZTools;

public class WalletThemeTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void usesSharedPaletteWhenAvailableAndFallsBackOnOlderTools() throws Exception {
        final int fallback = 0x12345678;
        Class<?> theme;
        try {
            theme = Class.forName("de.omegazirkel.risingworld.tools.ui.theme.UITheme", false,
                    OZTools.class.getClassLoader());
        } catch (ClassNotFoundException missingOnOlderTools) {
            assertEquals(fallback, WalletTheme.color("wallet.hud.amount", fallback));
            return;
        }

        Path data = temp.getRoot().toPath();
        Path custom = Files.createDirectories(data.resolve("themes/wallet-test"));
        Files.writeString(custom.resolve("theme.json"),
                "{\"colors\":{\"wallet.hud.amount\":\"#ABCDEF12\"}}");
        theme.getMethod("initialize", Path.class, String.class).invoke(null, data, "wallet-test");
        assertEquals(0xABCDEF12, WalletTheme.color("wallet.hud.amount", fallback));
        assertEquals(fallback, WalletTheme.color("wallet.missing", fallback));
    }
    @Test
    public void subscribesToLiveWalletColorsWhenToolsSupportsIt() throws Exception {
        java.util.List<Integer> colors = new java.util.ArrayList<>();
        Runnable remove = WalletCurrencyHud.registerThemeListener(
                () -> colors.add(WalletTheme.color("wallet.hud.amount", 0)));
        try {
            Class<?> theme;
            try {
                theme = Class.forName("de.omegazirkel.risingworld.tools.ui.theme.UITheme", false,
                        OZTools.class.getClassLoader());
                theme.getMethod("registerChangeListener", Runnable.class);
            } catch (ClassNotFoundException | NoSuchMethodException olderTools) {
                assertEquals(java.util.List.of(), colors);
                return;
            }

            theme.getMethod("initialize", Path.class, String.class).invoke(null, temp.getRoot().toPath(), "oz-default");
            colors.clear();
            var load = theme.getMethod("load", String.class);
            load.invoke(null, "oz-debug");
            int debugColor = WalletTheme.color("wallet.hud.amount", 0);
            load.invoke(null, "oz-default");
            int defaultColor = WalletTheme.color("wallet.hud.amount", 0);
            assertEquals(java.util.List.of(debugColor, defaultColor), colors);
            remove.run();
            load.invoke(null, "oz-debug");
            assertEquals(2, colors.size());
        } finally {
            remove.run();
        }
    }
}
