# History / Changelog / Commitlog

<https://www.conventionalcommits.org/en/v1.0.0/>

## Unreleased

## [0.14.0] - 2026-12-31

Shop and Marketplace now show the currencies used for trading, including zero balances. Hover over a currency icon for its name, code and exact balance. Trader accounts use the same layout on the right.

Install OZ Tools 0.46.0 before Wallet when using Shop 0.17.0 or Marketplace 0.11.0. Existing balances and currency definitions are preserved.

## [0.13.0] - 2026-12-26
- Show up to six inventory currencies in three columns with large item icons, white in-slot amounts and exact tooltips.

- Add a world currency registry, admin editor, validated custom icons and a shared selection overlay above the calling window. Preserve legacy balances and historical codes.

## [0.12.0] - 2026-12-19

- Wallet joins the Tools inventory sidebar between Inspector and Merger. Its rows and theme stay unchanged.

## [0.11.6] - 2026-12-11 | UI theme support

- Wallet inventory and overview adopt OZ Tools UI themes. The inventory wallet updates for connected players when the theme changes.
- Theme colors are provided by OZ Tools 0.34.0 or later. Older versions retain the existing appearance.

## [0.11.5] - 2026-12-04 | Localized tooltips

- Localized tooltips identify transaction reversal and system-account page controls.
- Requires OZ Tools 0.31.3 or later.

## [0.11.4] - 2026-12-01 | Rising World 0.9.4

- Reconcile world treasury annual capital during game-year rollover and retain the existing idempotent issuance correlation.
- Update the provided Rising World Plugin API to 0.9.4.


## [0.11.3] - 2026-11-27 | Transaction reversal lookup

- The administrator reversal dialog retrieves the selected ledger row by transaction ID and preserves its audit trail. Repeated reversal attempts leave balances and history intact.
- The dialog explains an already reversed transaction in German or English.

## [0.11.0] - 2026-09-25 | Faction accounts and world treasury

- feat: separate 100,000 world start capital from configurable 25,000 annual capital.
- feat: show optional faction balances/logs and admin faction accounts; allow confirmed system-account reversals.
- fix: add account-detail reversal actions, widen system account IDs, and correct page number substitution.

## [0.10.1] - 2026-09-25 | Localized audit language

- fix: translate the system-account audit-language setting and its options in DE/EN.

## [0.10.0] - 2026-09-23 | JSON-only settings runtime

- change: use world-scoped JSON settings only; transfer legacy Properties values manually.

## [0.9.3] - 2026-09-18 | Release pipeline compatibility

- fix: install PluginAPI 0.9.3.2 in release validation and publishing workflows.

## [0.9.2] - 2026-09-18 | Transaction reversals

- feat: let administrators create one confirmed, audited compensating transaction from the global transaction view while retaining the original ledger entry.

## [0.9.1] - 2026-09-11 | Plugin-setting localization

- fix: localize the world initial-capital setting in German and English.

## [0.9.0] - 2026-09-08 | Administrator grants

- feat: allow administrators to grant a positive Wallet amount to an online player with a durable audit reason.

## [0.8.1] - 2026-09-05 | PluginAPI compatibility

- build: update the bundled PluginAPI and default settings baseline for the native web release wave.
- change: migrate Wallet runtime settings and translations to JSON while retaining existing server configuration.

## [0.8.0] - 2026-08-10 | Annual world treasury

- feat: issue a catch-up world-account treasury payment for every missing in-game year, scaled to game speed and days per month and protected by immutable per-year correlations.

## [0.7.0] - 2026-08-08 | Player audit access

- feat: let administrators open a top-balance player's latest 100 Wallet transactions directly from the overview.

## [0.6.2] - 2026-08-07 | System-account overview

- fix: sort the administrator system-account overview by total balance descending

## [0.6.1] - 2026-08-06 | Audited system-account issuance

- feat: allow a system-account owner to issue funds into its own account with an immutable audit correlation id

## [0.6.0] - 2026-08-06 | System-account audit language

- feat: let administrators choose English or German for durable system-account transaction reasons
- feat: expose the selected language through the compatible Wallet bridge API

## [0.5.0] - 2026-08-05 | System accounts

- feat: add Wallet-owned virtual/system accounts with separate per-currency balances and audit history
- feat: expose idempotent player-to-system, system-to-player, and system-to-system transfer APIs
- feat: create a world revenue account and add an admin system-account overview with search and pagination
- feat: allow owning plugins to update system-account display metadata without changing identity
- fix: align and pad the system-account table, label its actions, and keep pagination inside the footer

> Corrects the semantic version of the already published `0.4.8` build; its feature set is superseded by this minor release.

## [0.4.7] - 2026-07-24 | Runtime architecture

- refactor: keep the plugin entry point limited to lifecycle wiring and event delegation
- change: update the shared OZ Tools dependency to version 0.23.8

## [0.4.5] - 2026-07-20 | Shared wallet overlay

- refactor: move the Wallet overlay into its own shared-base implementation with consistent tabs and controls

## [0.4.4] - 2026-07-20 | Advanced button controls

- change: update the shared OZ Tools UI dependency to the stable button controls

## [0.4.3] - 2026-07-20 | Update metadata

- change: publish the canonical GitHub release source for OZ Tools update management

## [0.4.2] - 2026-07-16 | Idempotent transfer contract

- feat: add public atomic, idempotent Wallet transfers for cross-plugin sagas

## [0.4.1] - 2026-07-14 | Icon set polish

- change: rename wallet and currency icon keys to their final semantic names

## [0.4.0] - 2026-06-08 | Admin wallet overview

- feat: add Wallet player shortcut visibility setting for `/ozt` and inventory shortcuts
- change: remove obsolete shared escape-close registration pending future API support

## [0.3.0] - 2026-05-26 | Wallet bridge and status panel

- feat: expose public Wallet currency-list API for sibling plugin dropdowns and bridge integrations
- feat: add shared Tools Info/Status panel content for Wallet and route info/status commands to it
- feat: expose default currency settings with grouped admin metadata and i18n labels
- refactor: route Wallet settings logging through the main `OZ.Wallet` logger
- feat: add admin top-20 positive standard-currency balance ranking with shared player-name lookup fallback
- feat: extend the inventory wallet panel to show up to five currencies sorted by descending balance
- fix: hide inventory wallet panel scrollbars

## [0.2.0] - 2026-05-18 | Admin wallet overview and inventory wallet panel

- feat: add GMT timestamp labels plus admin-only global transaction and world-balance wallet tabs
- feat: move the default-currency wallet display into an inventory-only side panel while keeping the existing player setting key
- feat: register the Wallet player data tab through OZ Tools `0.18.0`
- fix: restore colored one-line plugin welcome message
- fix: align the inventory wallet side panel with the top edge of the inventory background
- fix: raise the default welcome bonus to 100 and show more rows in wallet tables
- fix: trim wallet table height and make the admin audit-log row limit configurable

## [0.1.0] - 2026-05-15

- feat: create `OZ - Wallet` plugin from `rw-plugin-maven-template`
- feat: add currency registry, balances, transaction history, and public wallet API
- feat: add standalone `/wallet` UI with balances and latest transactions tabs
- feat: add default `OZC` currency settings and icon asset
- feat: widen wallet UI, localize labels, add balance cards, and use a dedicated radial wallet icon
- feat: add wallet player HUD setting, welcome toggle, default-currency API helpers, and AssetManager-backed wallet icons
- feat: add configurable one-time welcome bonus in the default currency for new players
- feat: show and update the default-currency HUD when the player wallet HUD setting is enabled
