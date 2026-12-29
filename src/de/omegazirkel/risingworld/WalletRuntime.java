package de.omegazirkel.risingworld;

import java.nio.file.Path;
import de.omegazirkel.risingworld.wallet.CurrencyRegistry;
import de.omegazirkel.risingworld.wallet.ui.CurrencyIcons;
import de.omegazirkel.risingworld.wallet.ui.CurrencySelector;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import net.risingworld.api.ui.UIElement;

import de.omegazirkel.risingworld.tools.Colors;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.OZLogger;
import de.omegazirkel.risingworld.tools.PlayerSettings;
import de.omegazirkel.risingworld.tools.db.SQLiteConnectionFactory;
import de.omegazirkel.risingworld.tools.settings.PlayerPluginAdminSettings;
import de.omegazirkel.risingworld.tools.ui.AssetManager;
import de.omegazirkel.risingworld.tools.ui.MenuItem;
import de.omegazirkel.risingworld.tools.ui.PlayerPluginSettingsOverlay;
import de.omegazirkel.risingworld.tools.ui.PluginInfoStatusProviders;
import de.omegazirkel.risingworld.tools.ui.PluginMenuManager;
import de.omegazirkel.risingworld.tools.ui.PluginShortcutVisibility;
import de.omegazirkel.risingworld.wallet.PluginGUI;
import de.omegazirkel.risingworld.wallet.PluginSettings;
import de.omegazirkel.risingworld.wallet.WalletBalanceResult;
import de.omegazirkel.risingworld.wallet.WalletBalance;
import de.omegazirkel.risingworld.wallet.WalletCurrenciesResult;
import de.omegazirkel.risingworld.wallet.WalletCurrencyResult;
import de.omegazirkel.risingworld.wallet.WalletErrorCode;
import de.omegazirkel.risingworld.wallet.WalletDatabase;
import de.omegazirkel.risingworld.wallet.WalletPluginInfoStatusProvider;
import de.omegazirkel.risingworld.wallet.WalletService;
import de.omegazirkel.risingworld.wallet.WalletTransactionResult;
import de.omegazirkel.risingworld.wallet.WorldTreasuryService;
import de.omegazirkel.risingworld.wallet.WalletTransferResult;
import de.omegazirkel.risingworld.wallet.AccountTransferResult;
import de.omegazirkel.risingworld.wallet.SystemAccountBalancesResult;
import de.omegazirkel.risingworld.wallet.SystemAccountResult;
import de.omegazirkel.risingworld.wallet.SystemAccountsResult;
import de.omegazirkel.risingworld.wallet.SystemAccountTransactionsResult;
import de.omegazirkel.risingworld.wallet.ui.WalletCurrencyHud;
import de.omegazirkel.risingworld.wallet.ui.CommerceBalances;
import de.omegazirkel.risingworld.wallet.ui.WalletPlayerPluginData;
import de.omegazirkel.risingworld.wallet.ui.WalletPlayerPluginSettings;
import de.omegazirkel.risingworld.tools.privacy.PlayerErasureService;
import net.risingworld.api.Server;
import net.risingworld.api.Plugin;
import net.risingworld.api.events.player.PlayerCommandEvent;
import net.risingworld.api.events.player.PlayerDisconnectEvent;
import net.risingworld.api.events.player.PlayerSpawnEvent;
import net.risingworld.api.objects.Player;
import de.omegazirkel.risingworld.tools.ui.InventorySidebar;
import net.risingworld.api.ui.UITarget;

class WalletRuntime extends Plugin {
    private PlayerErasureService.Registration erasureRegistration;
    private Runnable removeHudThemeListener;
    static final Colors c = Colors.getInstance();
    private static final String WELCOME_BONUS_CLAIMED_KEY = "oz.wallet.welcomeBonusClaimed";
    private static final String WELCOME_BONUS_REASON = "Welcome bonus";
    private static I18n t = null;
    private static PluginSettings s = null;
    private static PluginGUI gui;
    private static WalletService walletService;
    private CurrencyRegistry registry;
    private WalletDatabase database;
    private static PlayerSettings playerSettings;
    private static Connection sqliteCon;
    private static String worldSystemAccountId;
    private boolean worldTreasuryMonitoring;
    private int reconciledTreasuryYear = -1;
    public static String name;

    public static OZLogger logger() {
        return OZLogger.getInstance("OZ.Wallet");
    }

    @Override
    public void onEnable() {
        erasureRegistration = PlayerErasureService.register("wallet", request -> erasePlayerData(request.playerDbId()));
        name = this.getDescription("name");
        s = PluginSettings.getInstance((Wallet) this);
        t = I18n.getInstance(this);
        try {
            // Validate before the generic settings loader can recover a damaged legacy file to defaults.
            de.omegazirkel.risingworld.tools.settings.JsonSettingsFile.loadFlat(s.settingsPath());
            s.initSettings();
            sqliteCon = SQLiteConnectionFactory.open(this);
            database = new WalletDatabase(sqliteCon);
            playerSettings = new PlayerSettings(sqliteCon);
            registry = new CurrencyRegistry(database, name, s.settingsPath(),
                    key -> !key.startsWith("wallet-custom-") || CurrencyIcons.isValid((Wallet) this, key));
            walletService = new WalletService(database);
            projectDefault();
            String worldName = Server.getOption("World_Name");
            if (worldName == null || worldName.isBlank()) worldName = "world";
            worldSystemAccountId = "world::" + worldName.trim();
            boolean newWorldAccount = walletService.systemAccount(worldSystemAccountId).errorCode
                    == WalletErrorCode.ACCOUNT_NOT_FOUND;
            SystemAccountResult worldAccount = walletService.createSystemAccount(worldSystemAccountId, "WORLD",
                    "World treasury: " + worldName.trim(), name);
            if (!worldAccount.success) {
                logger().error("Failed to initialize world system account: " + worldAccount.message);
            } else if (newWorldAccount && s.worldInitialCapital > 0L) {
                WalletTransactionResult seed = walletService.creditSystemAccountIdempotent(worldSystemAccountId,
                        s.worldInitialCapital, "Initial world treasury capital", s.defaultCurrencyIdentifier, name,
                        "world:" + worldName.trim() + ":initial-capital");
                if (!seed.success) logger().error("Failed to fund new world account: " + seed.message);
            }
            if (worldAccount.success) {
                WorldTreasuryService treasury = new WorldTreasuryService(walletService, name);
                reconciledTreasuryYear = -1;
                reconcileWorldTreasury(treasury);
                worldTreasuryMonitoring = true;
                queueWorldTreasuryCheck(treasury);
            }
        } catch (SQLException | java.io.IOException | RuntimeException ex) {
            walletService = null;
            registry = null;
            logger().error("Wallet unavailable. Check currency configuration and database: " + ex.getMessage());
            return;
        }

        gui = PluginGUI.getInstance((Wallet) this, walletService);
        PluginShortcutVisibility.register(name, WalletPlayerPluginSettings::shortcutVisible);
        PluginMenuManager.registerPluginMenu(new MenuItem(name, "oz-wallet", "Wallet", p -> {
            p.hideRadialMenu(true);
            gui.openWallet(p);
        }));
        PlayerPluginSettingsOverlay.registerPlayerPluginSettings(new WalletPlayerPluginSettings(getDescription("version")));
        PlayerPluginSettingsOverlay.registerPlayerPluginData(new WalletPlayerPluginData(getDescription("version")));
        PlayerPluginSettingsOverlay.registerPlayerPluginAdminSettings(
                new PlayerPluginAdminSettings(name, getDescription("version"), () -> s.adminSettingsEntries(),
                        s::initSettings));
        PluginInfoStatusProviders.registerProvider(
                new WalletPluginInfoStatusProvider((Wallet) this, getDescription("version")));
        removeHudThemeListener = WalletCurrencyHud.registerThemeListener(
                () -> enqueue(this::refreshWalletHudThemes));
        refreshAllWalletHuds();
        logger().info(this.getName() + " Plugin is enabled version:" + this.getDescription("version"));
    }

    private void queueWorldTreasuryCheck(WorldTreasuryService treasury) {
        executeDelayed(30, () -> {
            if (!worldTreasuryMonitoring) return;
            reconcileWorldTreasury(treasury);
            queueWorldTreasuryCheck(treasury);
        });
    }

    private void reconcileWorldTreasury(WorldTreasuryService treasury) {
        int year = Server.getGameDate().getYear();
        if (year <= reconciledTreasuryYear || s.worldAnnualCapital == 0) return;
        WalletTransactionResult annualCapital = treasury.reconcile(worldSystemAccountId, year,
                Server.getGameTimeSpeed(), daysPerMonth(), s.defaultCurrencyIdentifier, s.worldAnnualCapital);
        if (annualCapital.success) {
            reconciledTreasuryYear = year;
        } else {
            logger().error("Failed to issue annual world treasury capital: " + annualCapital.message);
        }
    }

    private int daysPerMonth() {
        try {
            String configured = Server.getOption("Days_Per_Month");
            return configured == null ? WorldTreasuryService.STANDARD_DAYS_PER_MONTH
                    : Integer.parseInt(configured.trim());
        } catch (RuntimeException ex) {
            logger().warn("Could not read Days_Per_Month; using " + WorldTreasuryService.STANDARD_DAYS_PER_MONTH);
            return WorldTreasuryService.STANDARD_DAYS_PER_MONTH;
        }
    }

    @Override
    public void onDisable() {
        walletService = null;
        CommerceBalances.clearViews();
        registry = null;
        worldTreasuryMonitoring = false;
        Runnable removeListener = removeHudThemeListener;
        removeHudThemeListener = null;
        if (removeListener != null) removeListener.run();
        if (erasureRegistration != null) erasureRegistration.close();
        if (name != null) {
            PluginShortcutVisibility.unregister(name);
            PluginInfoStatusProviders.unregisterProvider(name);
        }
        for (Player player : Server.getAllPlayers()) {
            CurrencySelector.close(player);
            if (gui != null) gui.closeWallet(player);
            removeWalletHud(player);
        }

        if (sqliteCon != null) {
            try {
                sqliteCon.close();
            } catch (SQLException ex) {
                logger().error("Failed to close wallet database connection: " + ex.getMessage());
            }
        }
    }

    public void onSettingsChanged(Path settingsPath) {
        s.initSettings(settingsPath.toString());
        if (walletService != null) {
            refreshAllWalletHuds();
        }
    }

    public void onPlayerCommand(PlayerCommandEvent event) {
        Player player = event.getPlayer();
        String commandLine = event.getCommand();
        String[] cmdParts = commandLine.split(" ", 2);
        String command = cmdParts[0];

        if (command.equals("/" + s.walletCommand)) {
            if (cmdParts.length > 1 && cmdParts[1].toLowerCase().startsWith("grant")) {
                handleAdminGrant(player, cmdParts[1]);
                return;
            }
            if (cmdParts.length > 1
                    && (cmdParts[1].equalsIgnoreCase("status") || cmdParts[1].equalsIgnoreCase("info"))) {
                PluginInfoStatusProviders.show(player, name);
                return;
            }
            if (walletService == null) {
                player.sendTextMessage(c.error + this.getName() + ": wallet database is not available.");
                return;
            }
            gui.openWallet(player);
        }
    }

    private void handleAdminGrant(Player admin, String arguments) {
        String[] parts = arguments.trim().split("\\s+");
        String language = de.omegazirkel.risingworld.OZTools.getPlayerLanguage(admin);
        if (!admin.isAdmin()) {
            admin.sendTextMessage(t.get("tc.wallet.grant.not.admin", language));
            return;
        }
        if (parts.length < 3 || parts.length > 4) {
            admin.sendTextMessage(t.get("tc.wallet.grant.usage", language)
                    .replace("PH_PLUGIN_CMD", s.walletCommand));
            return;
        }
        long amount;
        try {
            amount = Long.parseLong(parts[2]);
        } catch (NumberFormatException ex) {
            amount = 0L;
        }
        Player recipient = Server.getPlayerByUID(parts[1]);
        if (recipient == null) {
            admin.sendTextMessage(t.get("tc.wallet.grant.player.not.found", language));
            return;
        }
        String currency = parts.length == 4 ? parts[3] : s.defaultCurrencyIdentifier;
        WalletTransactionResult result = deposit(recipient.getDbID(), amount,
                "Admin grant by " + admin.getUID(), currency, name);
        if (!result.success) {
            admin.sendTextMessage(t.get("tc.wallet.grant.failed", language));
            return;
        }
        admin.sendTextMessage(t.get("tc.wallet.grant.success", language)
                .replace("PH_AMOUNT", Long.toString(amount))
                .replace("PH_CURRENCY", currency)
                .replace("PH_PLAYER", recipient.getName()));
        recipient.sendTextMessage(t.get("tc.wallet.grant.received", de.omegazirkel.risingworld.OZTools.getPlayerLanguage(recipient))
                .replace("PH_AMOUNT", Long.toString(amount))
                .replace("PH_CURRENCY", currency));
    }

    public void onPlayerSpawnEvent(PlayerSpawnEvent event) {
        Player player = event.getPlayer();
        if (playerSettings != null) {
            player.setAttribute(
                    WalletPlayerPluginSettings.SHOW_WALLET_HUD_KEY,
                    playerSettings.getBoolean(player.getDbID(), WalletPlayerPluginSettings.SHOW_WALLET_HUD_KEY)
                            .orElse(true));
        }
        syncWalletHud(player);

        if (s.enableWelcomeMessage) {
            String lang = de.omegazirkel.risingworld.OZTools.getPlayerLanguage(player);
            player.sendTextMessage(t.get("tc.msg.plugin.welcome", lang)
                    .replace("PH_PLUGIN_NAME", getDescription("name"))
                    .replace("PH_PLUGIN_CMD", s.walletCommand)
                    .replace("PH_PLUGIN_VERSION", getDescription("version")));
        }

        grantWelcomeBonus(player);
    }

    public void onPlayerDisconnectEvent(PlayerDisconnectEvent event) {
        CurrencySelector.close(event.getPlayer());
        if (gui != null) gui.closeWallet(event.getPlayer());
        removeWalletHud(event.getPlayer());
    }

    private void grantWelcomeBonus(Player player) {
        if (walletService == null || playerSettings == null || !s.welcomeBonusEnabled) {
            return;
        }
        if (!s.welcomeBonusAmountValid || s.welcomeBonusAmount <= 0) {
            logger().warn("Welcome bonus disabled for player " + player.getDbID()
                    + ": welcomeBonus.amount must be a positive whole number.");
            return;
        }

        int playerDbId = player.getDbID();
        boolean alreadyClaimed;
        try {
            alreadyClaimed = playerSettings.getBoolean(playerDbId, WELCOME_BONUS_CLAIMED_KEY).orElse(false);
        } catch (RuntimeException ex) {
            logger().warn("Could not read welcome bonus claim flag for player " + playerDbId + ": " + ex.getMessage());
            return;
        }
        if (alreadyClaimed) {
            return;
        }

        WalletTransactionResult result = depositDefault(playerDbId, s.welcomeBonusAmount, WELCOME_BONUS_REASON, name);
        if (!result.success) {
            logger().warn("Welcome bonus booking failed for player " + playerDbId + ": " + result.message);
            return;
        }

        try {
            playerSettings.setBoolean(playerDbId, WELCOME_BONUS_CLAIMED_KEY, true);
        } catch (RuntimeException ex) {
            logger().warn("Could not write welcome bonus claim flag for player " + playerDbId + ": " + ex.getMessage());
            return;
        }

        String lang = de.omegazirkel.risingworld.OZTools.getPlayerLanguage(player);
        player.sendTextMessage(t.get("tc.wallet.welcome.bonus.granted", lang)
                .replace("PH_AMOUNT", Long.toString(s.welcomeBonusAmount))
                .replace("PH_CURRENCY", defaultCurrencyIdentifier()));
    }

    public WalletCurrencyResult registerCurrency(
            String currencyIdentifier,
            String name,
            String icon,
            String pluginIdentifier) {
        if (walletService == null) {
            return WalletCurrencyResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        if (WalletRuntime.name.equals(pluginIdentifier == null ? null : pluginIdentifier.trim())) {
            return WalletCurrencyResult.failure(WalletErrorCode.INVALID_ARGUMENT, "Use currency administration.");
        }
        WalletCurrencyResult result = walletService.registerCurrency(currencyIdentifier, name, icon, pluginIdentifier);
        if (result.success) {
            refreshAllWalletHuds();
        }
        return result;
    }

    public WalletTransactionResult deposit(
            int playerDbId,
            long value,
            String reason,
            String currencyIdentifier,
            String pluginIdentifier) {
        if (walletService == null) {
            return WalletTransactionResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        WalletTransactionResult result = walletService.deposit(playerDbId, value, reason, currencyIdentifier,
                pluginIdentifier);
        refreshOnlineWalletHudAfterTransaction(playerDbId, result);
        return result;
    }

    public WalletTransactionResult withdraw(
            int playerDbId,
            long value,
            String reason,
            String currencyIdentifier,
            String pluginIdentifier) {
        if (walletService == null) {
            return WalletTransactionResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        WalletTransactionResult result = walletService.withdraw(playerDbId, value, reason, currencyIdentifier,
                pluginIdentifier);
        refreshOnlineWalletHudAfterTransaction(playerDbId, result);
        return result;
    }

    /** Public v1 atomic, idempotent transfer contract for cross-plugin sagas. */
    public WalletTransferResult transferIdempotent(
            int payerDbId,
            int payeeDbId,
            long value,
            String reason,
            String currencyIdentifier,
            String pluginIdentifier,
            String correlationId) {
        if (walletService == null) {
            return WalletTransferResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        WalletTransferResult result = walletService.transferIdempotent(payerDbId, payeeDbId, value, reason,
                currencyIdentifier, pluginIdentifier, correlationId);
        if (result.success) {
            refreshOnlineWalletHud(payerDbId);
            refreshOnlineWalletHud(payeeDbId);
        }
        return result;
    }

    public UIElement commerceBalances(Player viewer, UIElement panel, List<String> codes,
            String accountId, String heading) {
        return new CommerceBalances((Wallet) this, viewer, codes, accountId,
                t, heading).above(panel);
    }

    public WalletBalanceResult balance(int playerDbId, String currencyIdentifier) {
        if (walletService == null) {
            return WalletBalanceResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        return walletService.balance(playerDbId, currencyIdentifier);
    }

    private void projectDefault() throws SQLException {
        var currency = walletService.refreshDefault();
        s.defaultCurrencyIdentifier = currency.getIdentifier();
        s.defaultCurrencyName = currency.getName();
        s.defaultCurrencyIcon = currency.getIconKey();
    }

    public String defaultCurrencyIdentifier() {
        return walletService == null ? "" : walletService.defaultCurrencyIdentifier();
    }

    public String migrationCurrencyIdentifier() {
        return registry == null ? null : registry.baseline();
    }

    /** A resolved identifier may now be stored in a listing, quote or other external record. */
    public synchronized String resolveCurrency(String requested) {
        if (registry == null || walletService == null) return null;
        String code = WalletService.normalizeCurrencyIdentifier(requested);
        if (code == null) return defaultCurrencyIdentifier();
        try {
            if (database.findCurrency(code).isEmpty()) return null;
            database.retainCurrency(code);
            return code;
        } catch (SQLException ex) {
            logger().warn("Cannot resolve currency: " + ex.getMessage());
            return null;
        }
    }

    public boolean selectCurrency(Player player, String current, boolean allowDefault,
            java.util.function.Consumer<String> selected, Runnable cancelled) {
        if (registry == null || selected == null) return false;
        return CurrencySelector.open(player, current, allowDefault, code -> {
            if (resolveCurrency(code) == null) {
                if (cancelled != null) cancelled.run();
                return;
            }
            selected.accept(code);
        }, cancelled);
    }

    public boolean saveCurrency(Player player, String original, String code, String label, String icon, boolean primary) {
        if (code == null || label == null || icon == null || label.isBlank() || label.length() > 100
                || (!PluginGUI.builtInIcons.contains(icon) && !CurrencyIcons.isValid((Wallet) this, icon))) return false;
        return changeCurrency(player, original, code, label, icon, primary);
    }

    public boolean deleteCurrency(Player player, String code) {
        return code != null && changeCurrency(player, code, null, null, null, false);
    }

    private synchronized boolean changeCurrency(Player player, String original, String code,
            String label, String icon, boolean primary) {
        if (player == null || !player.isConnected() || !player.isAdmin() || registry == null) return false;
        try {
            registry.edit(original, code, label, icon, primary);
            projectDefault();
        } catch (SQLException | java.io.IOException | RuntimeException ex) {
            logger().warn("Currency update rejected: " + ex.getMessage());
            return false;
        }
        if (icon != null) CurrencyIcons.load((Wallet) this, icon);
        refreshAllWalletHuds();
        return true;
    }

    /** Language selected by administrators for system-account audit reasons. */
    public String walletAuditLanguage() {
        return s == null ? "en" : s.auditLanguage;
    }

    public boolean databaseAvailable() {
        return walletService != null;
    }

    public WalletCurrencyResult defaultCurrency() {
        if (walletService == null) {
            return WalletCurrencyResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        return walletService.defaultCurrency();
    }

    public WalletCurrenciesResult listCurrencies() {
        if (walletService == null) {
            return WalletCurrenciesResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        return walletService.listCurrencies();
    }

    public WalletTransactionResult depositDefault(int playerDbId, long value, String reason, String pluginIdentifier) {
        return deposit(playerDbId, value, reason, s.defaultCurrencyIdentifier, pluginIdentifier);
    }

    public WalletTransactionResult withdrawDefault(int playerDbId, long value, String reason, String pluginIdentifier) {
        return withdraw(playerDbId, value, reason, s.defaultCurrencyIdentifier, pluginIdentifier);
    }

    public WalletBalanceResult balanceDefault(int playerDbId) {
        return balance(playerDbId, s.defaultCurrencyIdentifier);
    }

    public String worldSystemAccountId() {
        return worldSystemAccountId;
    }

    /** Called by the privacy coordinator after the player has stopped using the Wallet. */
    public boolean erasePlayerData(int playerDbId) {
        if (walletService == null || worldSystemAccountId == null || playerSettings == null) return false;
        try {
            walletService.erasePlayerData(playerDbId, worldSystemAccountId);
            playerSettings.erasePlayer(playerDbId);
            return true;
        } catch (SQLException | RuntimeException ex) {
            logger().error("Failed to erase wallet data for DBID " + playerDbId + ": " + ex.getMessage());
            return false;
        }
    }

    public SystemAccountResult createSystemAccount(String accountId, String accountType, String displayName,
            String pluginIdentifier) {
        if (walletService == null) return systemAccountDatabaseFailure();
        return walletService.createSystemAccount(accountId, accountType, displayName, pluginIdentifier);
    }

    public SystemAccountResult systemAccount(String accountId) {
        if (walletService == null) return systemAccountDatabaseFailure();
        return walletService.systemAccount(accountId);
    }

    public SystemAccountsResult listSystemAccounts(String search, int offset, int limit) {
        if (walletService == null) {
            return SystemAccountsResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        return walletService.listSystemAccounts(search, offset, limit);
    }

    public SystemAccountBalancesResult systemAccountBalances(String accountId) {
        if (walletService == null) {
            return SystemAccountBalancesResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        return walletService.systemAccountBalances(accountId);
    }

    public SystemAccountTransactionsResult systemAccountTransactions(String accountId, int limit) {
        if (walletService == null) {
            return SystemAccountTransactionsResult.failure(
                    de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        return walletService.systemAccountTransactions(accountId, limit);
    }

    public SystemAccountResult archiveSystemAccount(String accountId, String pluginIdentifier) {
        if (walletService == null) return systemAccountDatabaseFailure();
        return walletService.archiveSystemAccount(accountId, pluginIdentifier);
    }

    public SystemAccountResult updateSystemAccountDisplayName(String accountId, String displayName,
            String pluginIdentifier) {
        if (walletService == null) return systemAccountDatabaseFailure();
        return walletService.updateSystemAccountDisplayName(accountId, displayName, pluginIdentifier);
    }

    public AccountTransferResult transferPlayerToSystemIdempotent(int payerDbId, String payeeAccountId, long value,
            String reason, String currencyIdentifier, String pluginIdentifier, String correlationId) {
        if (walletService == null) return accountTransferDatabaseFailure();
        AccountTransferResult result = walletService.transferPlayerToSystemIdempotent(payerDbId, payeeAccountId,
                value, reason, currencyIdentifier, pluginIdentifier, correlationId);
        if (result.success) {
            refreshOnlineWalletHud(payerDbId, payeeAccountId);
        }
        return result;
    }

    public AccountTransferResult transferSystemToPlayerIdempotent(String payerAccountId, int payeeDbId, long value,
            String reason, String currencyIdentifier, String pluginIdentifier, String correlationId) {
        if (walletService == null) return accountTransferDatabaseFailure();
        AccountTransferResult result = walletService.transferSystemToPlayerIdempotent(payerAccountId, payeeDbId,
                value, reason, currencyIdentifier, pluginIdentifier, correlationId);
        if (result.success) {
            refreshOnlineWalletHud(payeeDbId, payerAccountId);
        }
        return result;
    }

    public AccountTransferResult transferSystemToSystemIdempotent(String payerAccountId, String payeeAccountId,
            long value, String reason, String currencyIdentifier, String pluginIdentifier, String correlationId) {
        if (walletService == null) return accountTransferDatabaseFailure();
        var result = walletService.transferSystemToSystemIdempotent(payerAccountId, payeeAccountId, value, reason,
                currencyIdentifier, pluginIdentifier, correlationId);
        if (result.success) refreshCommerce(0, payerAccountId, payeeAccountId);
        return result;
    }

    public AccountTransferResult transferWorldToSystemIdempotent(String payeeAccountId, long value, String reason,
            String currencyIdentifier, String pluginIdentifier, String correlationId) {
        if (walletService == null || worldSystemAccountId == null) return accountTransferDatabaseFailure();
        var result = walletService.transferWorldToSystemIdempotent(worldSystemAccountId, payeeAccountId, value, reason,
                currencyIdentifier, pluginIdentifier, correlationId);
        if (result.success) refreshCommerce(0, payeeAccountId);
        return result;
    }

    public WalletTransactionResult creditSystemAccountIdempotent(String accountId, long value, String reason,
            String currencyIdentifier, String pluginIdentifier, String correlationId) {
        if (walletService == null) {
            return WalletTransactionResult.failure(de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                    "Wallet database is not available.");
        }
        var result = walletService.creditSystemAccountIdempotent(accountId, value, reason, currencyIdentifier,
                pluginIdentifier, correlationId);
        if (result.success) refreshCommerce(0, accountId);
        return result;
    }

    public AccountTransferResult transferPlayerToWorldIdempotent(int payerDbId, long value, String reason,
            String currencyIdentifier, String pluginIdentifier, String correlationId) {
        if (worldSystemAccountId == null) return accountTransferDatabaseFailure();
        return transferPlayerToSystemIdempotent(payerDbId, worldSystemAccountId, value, reason, currencyIdentifier,
                pluginIdentifier, correlationId);
    }

    public AccountTransferResult reverseAccountTransferIdempotent(String originalCorrelationId,
            String reversalCorrelationId, String reason, String pluginIdentifier) {
        if (walletService == null) return accountTransferDatabaseFailure();
        AccountTransferResult result = walletService.reverseAccountTransferIdempotent(originalCorrelationId,
                reversalCorrelationId, reason, pluginIdentifier);
        if (result.success && result.transfer != null) {
            refreshCommerce(0);
            if ("PLAYER".equals(result.transfer.getPayerKind())) {
                refreshOnlineWalletHud(Integer.parseInt(result.transfer.getPayerReference()));
            }
            if ("PLAYER".equals(result.transfer.getPayeeKind())) {
                refreshOnlineWalletHud(Integer.parseInt(result.transfer.getPayeeReference()));
            }
        }
        return result;
    }

    private static SystemAccountResult systemAccountDatabaseFailure() {
        return SystemAccountResult.failure(de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                "Wallet database is not available.");
    }

    private static AccountTransferResult accountTransferDatabaseFailure() {
        return AccountTransferResult.failure(de.omegazirkel.risingworld.wallet.WalletErrorCode.DATABASE_ERROR,
                "Wallet database is not available.");
    }

    public static PlayerSettings playerSettings() {
        return playerSettings;
    }

    public static boolean isWalletHudEnabled(Player player) {
        if (player.hasAttribute(WalletPlayerPluginSettings.SHOW_WALLET_HUD_KEY)) {
            Object value = player.getAttribute(WalletPlayerPluginSettings.SHOW_WALLET_HUD_KEY);
            return value instanceof Boolean ? (Boolean) value : true;
        }
        if (playerSettings == null) {
            return true;
        }
        return playerSettings.getBoolean(player.getDbID(), WalletPlayerPluginSettings.SHOW_WALLET_HUD_KEY).orElse(true);
    }

    private static boolean sidebarAvailable() {
        try {
            Class.forName("de.omegazirkel.risingworld.tools.ui.InventorySidebar", false,
                    OZTools.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException olderTools) {
            return false;
        }
    }

    public static void syncWalletHud(Player player) {
        if (player == null || walletService == null || playerSettings == null || !player.isConnected()
                || !player.isSpawned() || !isWalletHudEnabled(player)) {
            removeWalletHud(player);
            return;
        }

        List<WalletBalance> balances;
        try {
            balances = walletService.listBalancesForPlayer(player.getDbID(), s.defaultCurrencyIdentifier).stream()
                    .sorted(Comparator.comparingLong(WalletBalance::getBalance).reversed()
                            .thenComparing(balance -> !balance.getCurrency().isDefaultCurrency())
                            .thenComparing(balance -> balance.getCurrency().getIdentifier()))
                    .limit(WalletCurrencyHud.MAX_CURRENCIES)
                    .toList();
        } catch (SQLException ex) {
            logger().warn("Could not load wallet HUD balances for player " + player.getDbID() + ": "
                    + ex.getMessage());
            return;
        }

        Object existing = player.getAttribute(WalletCurrencyHud.ATTRIBUTE_KEY);
        if (existing instanceof WalletCurrencyHud hud) {
            hud.update(balances);
            return;
        }

        WalletCurrencyHud hud = new WalletCurrencyHud(
                player,
                t.get("tc.wallet.inventory.panel.title", player),
                balances);
        if (sidebarAvailable()) {
            InventorySidebar.register(player, WalletCurrencyHud.ATTRIBUTE_KEY, 200, hud);
        } else {
            // Preserve the original placement when paired with a pre-sidebar Tools build.
            hud.setPosition(78, 20.5f, true);
            player.addUIElement(hud, UITarget.Inventory);
        }
        player.setAttribute(WalletCurrencyHud.ATTRIBUTE_KEY, hud);
    }

    public static void removeWalletHud(Player player) {
        if (player == null) {
            return;
        }
        Object existing = player.getAttribute(WalletCurrencyHud.ATTRIBUTE_KEY);
        if (existing instanceof WalletCurrencyHud hud) {
            if (sidebarAvailable()) InventorySidebar.unregister(player, hud);
            else if (player.isConnected()) player.removeUIElement(hud);
        }
        player.deleteAttribute(WalletCurrencyHud.ATTRIBUTE_KEY);
    }

    private void refreshCommerce(int playerId, String... accounts) {
        // A presentation failure must never turn a confirmed transfer into a failed call.
        try {
            enqueue(() -> {
                if (walletService != null) CommerceBalances.refreshMatching(playerId, accounts);
            });
        } catch (RuntimeException ex) {
            logger().warn("Could not queue balance refresh: " + ex.getMessage());
        }
    }

    private void refreshOnlineWalletHudAfterTransaction(int playerDbId, WalletTransactionResult result) {
        if (!result.success) {
            return;
        }
        refreshOnlineWalletHud(playerDbId);
    }

    private void refreshOnlineWalletHud(int playerDbId, String... accounts) {
        refreshCommerce(playerDbId, accounts);
        Player player = Server.getPlayerByDbID(playerDbId);
        if (player != null && player.isConnected() && player.isSpawned() && isWalletHudEnabled(player)) {
            syncWalletHud(player);
        }
    }

    private void refreshWalletHudThemes() {
        if (removeHudThemeListener == null) return;
        for (Player player : Server.getAllPlayers()) {
            if (player != null && player.isConnected()
                    && player.getAttribute(WalletCurrencyHud.ATTRIBUTE_KEY) instanceof WalletCurrencyHud hud) {
                hud.refreshTheme();
            }
        }
    }

    private void refreshAllWalletHuds() {
        refreshCommerce(0);
        for (Player player : Server.getAllPlayers()) {
            syncWalletHud(player);
        }
    }

    public PluginSettings getSettings() {
        return s;
    }
}
