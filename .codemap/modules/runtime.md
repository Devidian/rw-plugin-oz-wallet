# Wallet runtime and UI
<!-- codemap-id: rw-plugin-oz-wallet/runtime -->

## Responsibility

Wire plugin lifecycle, wallet commands, player settings and overlays. [Descriptor](../../src/resources/plugin.yml) names `Wallet` as the sole registered listener.

## Source and tests

- [`Wallet`](../../src/de/omegazirkel/risingworld/Wallet.java) forwards enable, disable, settings refresh, commands and spawn/disconnect events to [`WalletRuntime`](../../src/de/omegazirkel/risingworld/WalletRuntime.java). Runtime opens SQLite, constructs the ledger, registers erasure handling and releases resources on disable.
- [`PluginSettings`](../../src/de/omegazirkel/risingworld/wallet/PluginSettings.java) loads [defaults](../../src/settings.default.json). [`PluginGUI`](../../src/de/omegazirkel/risingworld/wallet/PluginGUI.java) opens the [`WalletOverlay`](../../src/de/omegazirkel/risingworld/wallet/ui/WalletOverlay.java). [`WalletCurrencyHud`](../../src/de/omegazirkel/risingworld/wallet/ui/WalletCurrencyHud.java) owns the two-row ItemSlot grid, compact amounts and exact tooltips ([tests](../../tests/de/omegazirkel/risingworld/wallet/ui/WalletCurrencyHudTest.java)). WalletRuntime registers it at order 200 in the Tools InventorySidebar when available.
- The administrator-only currencies tab opens the [editor](../../src/de/omegazirkel/risingworld/wallet/ui/CurrencyEditor.java). The [selector](../../src/de/omegazirkel/risingworld/wallet/ui/CurrencySelector.java) shares its tiles and returns an empty identifier for dynamic default selection. [Currency icons](../../src/de/omegazirkel/risingworld/wallet/ui/CurrencyIcons.java) validate uploads and persist custom PNGs under generated keys. [Icon tests](../../tests/de/omegazirkel/risingworld/wallet/ui/CurrencyIconsTest.java) cover content, dimensions and reopening.
- The [ledger](ledger.md) has automated tests. Lifecycle and player UI should follow the [repository validation workflow](../../AGENTS.md).

Commerce balances use wrapping ItemSlot rows for the viewer and an optional mirrored system account. Wallet refreshes open views after successful transfers. Custom names use the configured text unless translated under tc.commerce.names. [CommerceBalances](../../src/de/omegazirkel/risingworld/wallet/ui/CommerceBalances.java) and [tests](../../tests/de/omegazirkel/risingworld/wallet/ui/CommerceBalancesTest.java) cover ordering, wrapping and amounts.
