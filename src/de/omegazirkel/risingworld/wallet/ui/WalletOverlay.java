package de.omegazirkel.risingworld.wallet.ui;

import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

import de.omegazirkel.risingworld.Wallet;
import de.omegazirkel.risingworld.wallet.PluginGUI;
import de.omegazirkel.risingworld.wallet.WalletBalance;
import de.omegazirkel.risingworld.wallet.WalletCurrency;
import de.omegazirkel.risingworld.wallet.WalletErrorCode;
import de.omegazirkel.risingworld.wallet.WalletService;
import de.omegazirkel.risingworld.wallet.WalletTransaction;
import de.omegazirkel.risingworld.wallet.SystemAccount;
import de.omegazirkel.risingworld.wallet.SystemAccountBalance;
import de.omegazirkel.risingworld.wallet.SystemAccountBalancesResult;
import de.omegazirkel.risingworld.wallet.SystemAccountTransaction;
import de.omegazirkel.risingworld.wallet.SystemAccountTransactionsResult;
import de.omegazirkel.risingworld.wallet.SystemAccountsResult;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.PlayerDatabaseHelper;
import de.omegazirkel.risingworld.tools.PlayerDatabaseHelper.PlayerRecord;
import de.omegazirkel.risingworld.tools.bridge.FactionBridge;
import de.omegazirkel.risingworld.tools.ui.AdvancedButton;
import de.omegazirkel.risingworld.tools.ui.AdvancedButtonFactory;
import de.omegazirkel.risingworld.tools.ui.BasePluginOverlayWithTabs;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import de.omegazirkel.risingworld.tools.ui.table.TableCell;
import de.omegazirkel.risingworld.tools.ui.table.TableRow;
import de.omegazirkel.risingworld.tools.ui.table.TableScrollView;
import net.risingworld.api.Server;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.MessageBoxButtons;
import net.risingworld.api.ui.UIScrollView;
import net.risingworld.api.ui.UITextField;
import net.risingworld.api.ui.UIScrollView.ScrollViewMode;
import net.risingworld.api.ui.style.DisplayStyle;
import net.risingworld.api.ui.style.FlexDirection;
import net.risingworld.api.ui.style.Font;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.ScaleMode;
import net.risingworld.api.ui.style.TextAnchor;
import net.risingworld.api.ui.style.Unit;
import net.risingworld.api.ui.style.Wrap;

public class WalletOverlay extends BasePluginOverlayWithTabs {
    private static final float TABLE_SCROLL_BODY_HEIGHT = 368f;

    private final Wallet plugin;
    private final WalletService service;
    private final FactionBridge factions;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm");
    private String activeWalletTab = "balances";
    private String systemAccountSearch = "";
    private int systemAccountOffset;
    private String systemAccountDetailId;
    private Integer playerTransactionDetailDbId;
    private static final int SYSTEM_ACCOUNT_PAGE_SIZE = 50;

    public WalletOverlay(Player player, Wallet plugin, WalletService service) {
        super(player, p -> p.deleteAttribute("wallet.ui.overlay"));
        this.plugin = plugin;
        this.service = service;
        this.factions = new FactionBridge(plugin);
        dateFormat.setTimeZone(TimeZone.getTimeZone("GMT"));
        rebuild();
    }

    @Override
    protected I18n t() {
        return I18n.getInstance(Wallet.name);
    }

    @Override
    protected String titleText() {
        return t().get("tc.wallet.title", uiPlayer);
    }

    @Override
    protected String descriptionText() {
        return "";
    }

    @Override
    protected String legendText() {
        return "";
    }

    @Override
    protected void setupTabs() {
        setupTabContainer();
        addTab(t().get("tc.wallet.tab.balances", uiPlayer), 150, "balances".equals(activeWalletTab), () -> selectTab("balances"));
        addTab(t().get("tc.wallet.tab.transactions", uiPlayer), 185, "transactions".equals(activeWalletTab), () -> selectTab("transactions"));
        if (factionAccountId() != null) {
            addTab(t().get("tc.wallet.tab.faction.balances", uiPlayer), 190,
                    "factionBalances".equals(activeWalletTab), () -> selectTab("factionBalances"));
            if (canViewFactionLog()) addTab(t().get("tc.wallet.tab.faction.transactions", uiPlayer), 165,
                    "factionTransactions".equals(activeWalletTab), () -> selectTab("factionTransactions"));
        }
        if (uiPlayer.isAdmin()) {
            addTab(t().get("tc.wallet.tab.currencies", uiPlayer), 140, "currencies".equals(activeWalletTab),
                    true, () -> selectTab("currencies"));
            addTab(t().get("tc.wallet.tab.admin.transactions", uiPlayer), 160, "adminTransactions".equals(activeWalletTab), true, () -> selectTab("adminTransactions"));
            addTab(t().get("tc.wallet.tab.global.balances", uiPlayer), 190, "globalBalances".equals(activeWalletTab), true, () -> selectTab("globalBalances"));
            addTab(t().get("tc.wallet.tab.top.balances", uiPlayer), 160, "topBalances".equals(activeWalletTab), true, () -> selectTab("topBalances"));
            addTab(t().get("tc.wallet.tab.system.accounts", uiPlayer), 150,
                    "systemAccounts".equals(activeWalletTab), true, () -> selectTab("systemAccounts"));
            if (factions.isAvailable()) addTab(t().get("tc.wallet.tab.faction.accounts", uiPlayer), 175,
                    "factionAccounts".equals(activeWalletTab), true, () -> selectTab("factionAccounts"));
        }
        showActiveTab();
    }

    private void selectTab(String tab) {
        activeWalletTab = tab;
        rebuild();
    }

    private void showActiveTab() {
        if ("currencies".equals(activeWalletTab) && uiPlayer.isAdmin()) showCurrencies();
        else if ("transactions".equals(activeWalletTab)) showTransactions();
        else if ("factionBalances".equals(activeWalletTab)) showFactionBalances();
        else if ("factionTransactions".equals(activeWalletTab)) showFactionTransactions();
        else if ("factionAccounts".equals(activeWalletTab)) showFactionAccounts();
        else if ("adminTransactions".equals(activeWalletTab)) showAdminTransactions();
        else if ("globalBalances".equals(activeWalletTab)) showGlobalBalances();
        else if ("topBalances".equals(activeWalletTab)) showTopBalances();
        else if ("systemAccounts".equals(activeWalletTab)) showSystemAccounts();
        else showBalances();
    }

    @Override
    protected void close() {
        PluginGUI.getInstance().closeWallet(uiPlayer);
    }

    private void showCurrencies() {
        var result = service.listCurrencies();
        if (!result.success) {
            body.addChild(message(t().get("tc.wallet.err.database.unavailable", uiPlayer)));
            return;
        }
        var create = actionButton(t().get("tc.wallet.currency.create", uiPlayer), () -> editCurrency(null));
        create.setPosition(12, 8, false);
        create.setSize(230, 36, false);
        body.addChild(create);
        body.addChild(CurrencySelector.tiles(uiPlayer, result.currencies.stream()
                .filter(c -> Wallet.name.equals(c.getPluginIdentifier())).toList(), null, 52, this::editCurrency));
    }

    private void editCurrency(WalletCurrency original) {
        if (uiPlayer.isAdmin() && uiPlayer.getAttribute("wallet.ui.overlay") == this) {
            addChild(new CurrencyEditor(uiPlayer, plugin, original, this));
        }
    }

    void finishEditing(CurrencyEditor editor) {
        if (editor.getParent() != this) return;
        removeChild(editor);
        if (uiPlayer.getAttribute("wallet.ui.overlay") == this) rebuild();
    }

    private String factionAccountId() {
        return factions.isAvailable() ? factions.factionAccountIdForPlayer(uiPlayer.getDbID()) : null;
    }

    private boolean canViewFactionLog() {
        String role = factions.factionRoleForPlayer(uiPlayer.getDbID());
        return factionAccountId() != null && ("OFFICER".equals(role) || "LEADER".equals(role));
    }

    private void showFactionBalances() {
        body.removeAllChilds();
        String accountId = factionAccountId();
        if (accountId == null) { selectTab("balances"); return; }
        SystemAccountBalancesResult result = service.systemAccountBalances(accountId);
        if (!result.success) { body.addChild(message(t().get("tc.wallet.err.load.balances", uiPlayer))); return; }
        UIScrollView scroll = new UIScrollView(ScrollViewMode.Vertical);
        scroll.setPosition(0, 0, false);
        scroll.setSize(100, 100, true);
        OZUIElement content = new OZUIElement();
        content.style.width.set(100, Unit.Percent);
        content.style.height.set(Math.max(407, ((result.balances.size() + 2) / 3) * 144), Unit.Pixel);
        content.style.display.set(DisplayStyle.Flex);
        content.style.flexDirection.set(FlexDirection.Row);
        content.style.flexWrap.set(Wrap.Wrap);
        for (SystemAccountBalance balance : result.balances) content.addChild(balanceCard(
                new WalletBalance(uiPlayer.getDbID(), balance.getCurrency(), balance.getBalance(), 0L)));
        scroll.addChild(content);
        body.addChild(scroll);
    }

    private void showFactionTransactions() {
        body.removeAllChilds();
        if (!canViewFactionLog()) { selectTab("balances"); return; }
        showSystemAccountTransactions(factionAccountId(), false);
    }

    private void showFactionAccounts() {
        if (!uiPlayer.isAdmin() || !factions.isAvailable()) { selectTab("balances"); return; }
        body.removeAllChilds();
        if (systemAccountDetailId != null) { showSystemAccountTransactions(systemAccountDetailId); return; }
        SystemAccountsResult accounts = service.listSystemAccounts("", 0, 100);
        if (!accounts.success) { body.addChild(message(t().get("tc.wallet.err.load.system.accounts", uiPlayer))); return; }
        TableScrollView table = new TableScrollView(Arrays.asList(
                t().get("tc.wallet.col.account.id", uiPlayer), t().get("tc.wallet.col.account", uiPlayer),
                t().get("tc.wallet.col.amount", uiPlayer), t().get("tc.wallet.col.actions", uiPlayer)),
                Arrays.asList(38f, 22f, 26f, 14f));
        table.setPosition(0, 0, false);
        table.style.width.set(100, Unit.Percent);
        table.setScrollBodyHeight(TABLE_SCROLL_BODY_HEIGHT);
        for (int offset = 0; offset < accounts.total; offset += 100) {
            SystemAccountsResult page = offset == 0 ? accounts : service.listSystemAccounts("", offset, 100);
            if (!page.success) break;
            for (SystemAccount account : page.accounts) {
                if (!"FACTION".equalsIgnoreCase(account.getAccountType())) continue;
                table.addRow(new TableRow(new ArrayList<>(Arrays.asList(
                        cell(account.getAccountId(), 38f), cell(account.getDisplayName(), 22f),
                        cell(systemBalanceSummary(account.getAccountId()), 26f),
                        new TableCell(detailButton(account.getAccountId()), 14f)))));
            }
        }
        body.addChild(table.getRoot());
    }

    private void showBalances() {
        activeWalletTab = "balances";
        body.removeAllChilds();
        try {
            List<WalletBalance> balances = service.listBalancesForPlayer(
                    uiPlayer.getDbID(),
                    plugin.getSettings().defaultCurrencyIdentifier);
            if (balances.isEmpty()) {
                body.addChild(message(t().get("tc.wallet.empty.balances", uiPlayer)));
                return;
            }

            UIScrollView scrollView = new UIScrollView(ScrollViewMode.Vertical);
            scrollView.setPivot(Pivot.UpperLeft);
            scrollView.setPosition(0, 0, false);
            scrollView.setSize(100, 100, true);
            scrollView.setMouseWheelScrollSize(32);

            OZUIElement content = new OZUIElement();
            content.setPivot(Pivot.UpperLeft);
            content.setPosition(0, 0, false);
            content.style.width.set(100, Unit.Percent);
            content.style.height.set(Math.max(407, ((balances.size() + 2) / 3) * 144), Unit.Pixel);
            content.style.display.set(DisplayStyle.Flex);
            content.style.flexDirection.set(FlexDirection.Row);
            content.style.flexWrap.set(Wrap.Wrap);
            scrollView.addChild(content);

            for (WalletBalance balance : balances) {
                content.addChild(balanceCard(balance));
            }
            body.addChild(scrollView);
        } catch (SQLException ex) {
            Wallet.logger().error("Failed to render wallet balances: " + ex.getMessage());
            body.addChild(message(t().get("tc.wallet.err.load.balances", uiPlayer)));
        }
    }

    private void showTransactions() {
        activeWalletTab = "transactions";
        body.removeAllChilds();
        try {
            List<WalletTransaction> transactions = service.listLatestTransactions(uiPlayer.getDbID(), 100);
            if (transactions.isEmpty()) {
                body.addChild(message(t().get("tc.wallet.empty.transactions", uiPlayer)));
                return;
            }
            TableScrollView table = new TableScrollView(
                    Arrays.asList(
                            t().get("tc.wallet.col.amount", uiPlayer),
                            t().get("tc.wallet.col.currency", uiPlayer),
                            t().get("tc.wallet.col.source", uiPlayer),
                            t().get("tc.wallet.col.reason", uiPlayer),
                            t().get("tc.wallet.col.date", uiPlayer)),
                    Arrays.asList(12f, 20f, 18f, 32f, 18f));
            table.setPosition(0, 0, false);
            table.style.width.set(100, Unit.Percent);
            table.setScrollBodyHeight(TABLE_SCROLL_BODY_HEIGHT);
            for (WalletTransaction tx : transactions) {
                table.addRow(new TableRow(new ArrayList<>(Arrays.asList(
                        cell(formatDelta(tx.getDelta()), 12f),
                        cell(tx.getCurrency().getName(), 20f),
                        cell(tx.getPluginIdentifier(), 18f),
                        cell(tx.getReason(), 32f),
                        cell(dateFormat.format(new Date(tx.getCreatedAt())), 18f)))));
            }
            body.addChild(table.getRoot());
        } catch (SQLException ex) {
            Wallet.logger().error("Failed to render wallet transactions: " + ex.getMessage());
            body.addChild(message(t().get("tc.wallet.err.load.transactions", uiPlayer)));
        }
    }

    private void showAdminTransactions() {
        if (!uiPlayer.isAdmin()) {
            return;
        }
        activeWalletTab = "adminTransactions";
        body.removeAllChilds();
        try {
            List<WalletTransaction> transactions = service.listLatestGlobalTransactions(plugin.getSettings().auditLogLimit);
            if (transactions.isEmpty()) {
                body.addChild(message(t().get("tc.wallet.empty.transactions", uiPlayer)));
                return;
            }
            TableScrollView table = new TableScrollView(
                    Arrays.asList(
                            t().get("tc.wallet.col.player", uiPlayer),
                            t().get("tc.wallet.col.amount", uiPlayer),
                            t().get("tc.wallet.col.currency", uiPlayer),
                            t().get("tc.wallet.col.source", uiPlayer),
                            t().get("tc.wallet.col.reason", uiPlayer),
                            t().get("tc.wallet.col.date", uiPlayer),
                            t().get("tc.wallet.col.actions", uiPlayer)),
                    Arrays.asList(15f, 10f, 16f, 14f, 23f, 14f, 8f));
            table.setPosition(0, 0, false);
            table.style.width.set(100, Unit.Percent);
            table.setScrollBodyHeight(TABLE_SCROLL_BODY_HEIGHT);
            for (WalletTransaction tx : transactions) {
                table.addRow(new TableRow(new ArrayList<>(Arrays.asList(
                        cell(playerName(tx.getPlayerDbId()), 15f),
                        cell(formatDelta(tx.getDelta()), 10f),
                        cell(tx.getCurrency().getName(), 16f),
                        cell(tx.getPluginIdentifier(), 14f),
                        cell(tx.getReason(), 23f),
                        cell(dateFormat.format(new Date(tx.getCreatedAt())), 14f),
                        reversalAction(tx, 8f)))));
            }
            body.addChild(table.getRoot());
        } catch (SQLException ex) {
            Wallet.logger().error("Failed to render wallet admin transactions: " + ex.getMessage());
            body.addChild(message(t().get("tc.wallet.err.load.transactions", uiPlayer)));
        }
    }

    private void showGlobalBalances() {
        if (!uiPlayer.isAdmin()) {
            return;
        }
        activeWalletTab = "globalBalances";
        body.removeAllChilds();
        try {
            List<WalletBalance> balances = service.listGlobalBalances();
            if (balances.isEmpty()) {
                body.addChild(message(t().get("tc.wallet.empty.global.balances", uiPlayer)));
                return;
            }
            TableScrollView table = new TableScrollView(
                    Arrays.asList(
                            t().get("tc.wallet.col.currency", uiPlayer),
                            t().get("tc.wallet.col.identifier", uiPlayer),
                            t().get("tc.wallet.col.global.balance", uiPlayer),
                            t().get("tc.wallet.col.source", uiPlayer)),
                    Arrays.asList(32f, 18f, 24f, 26f));
            table.setPosition(0, 0, false);
            table.style.width.set(100, Unit.Percent);
            table.setScrollBodyHeight(TABLE_SCROLL_BODY_HEIGHT);
            for (WalletBalance balance : balances) {
                WalletCurrency currency = balance.getCurrency();
                table.addRow(new TableRow(new ArrayList<>(Arrays.asList(
                        cell(currency.getName(), 32f),
                        cell(currency.getIdentifier(), 18f),
                        cell(Long.toString(balance.getBalance()), 24f),
                        cell(currency.getPluginIdentifier(), 26f)))));
            }
            body.addChild(table.getRoot());
        } catch (SQLException ex) {
            Wallet.logger().error("Failed to render wallet global balances: " + ex.getMessage());
            body.addChild(message(t().get("tc.wallet.err.load.balances", uiPlayer)));
        }
    }

    private void showTopBalances() {
        if (!uiPlayer.isAdmin()) {
            return;
        }
        activeWalletTab = "topBalances";
        body.removeAllChilds();
        try {
            if (playerTransactionDetailDbId != null) {
                showPlayerTransactions(playerTransactionDetailDbId);
                return;
            }
            List<WalletBalance> balances = service.listTopBalances(plugin.getSettings().defaultCurrencyIdentifier, 20);
            if (balances.isEmpty()) {
                body.addChild(message(t().get("tc.wallet.empty.top.balances", uiPlayer)));
                return;
            }
            Set<Integer> playerDbIds = new LinkedHashSet<>();
            for (WalletBalance balance : balances) {
                playerDbIds.add(balance.getPlayerDbId());
            }
            Map<Integer, PlayerRecord> playerRecords = PlayerDatabaseHelper.findPlayersByDbIds(plugin, playerDbIds);
            TableScrollView table = new TableScrollView(
                    Arrays.asList(
                            t().get("tc.wallet.col.rank", uiPlayer),
                            t().get("tc.wallet.col.player", uiPlayer),
                            t().get("tc.wallet.col.amount", uiPlayer),
                            t().get("tc.wallet.col.currency", uiPlayer),
                            t().get("tc.wallet.col.identifier", uiPlayer),
                            t().get("tc.wallet.col.source", uiPlayer),
                            t().get("tc.wallet.col.actions", uiPlayer)),
                    Arrays.asList(7f, 22f, 14f, 18f, 12f, 15f, 12f));
            table.setPosition(0, 0, false);
            table.style.width.set(100, Unit.Percent);
            table.setScrollBodyHeight(TABLE_SCROLL_BODY_HEIGHT);
            int rank = 1;
            for (WalletBalance balance : balances) {
                WalletCurrency currency = balance.getCurrency();
                table.addRow(new TableRow(new ArrayList<>(Arrays.asList(
                        cell("#" + rank, 7f),
                        cell(playerName(balance.getPlayerDbId(), playerRecords), 22f),
                        cell(Long.toString(balance.getBalance()), 14f),
                        cell(currency.getName(), 18f),
                        cell(currency.getIdentifier(), 12f),
                        cell(currency.getPluginIdentifier(), 15f),
                        new TableCell(playerDetailButton(balance.getPlayerDbId()), 12f)))));
                rank++;
            }
            body.addChild(table.getRoot());
        } catch (SQLException ex) {
            Wallet.logger().error("Failed to render wallet top balances: " + ex.getMessage());
            body.addChild(message(t().get("tc.wallet.err.load.balances", uiPlayer)));
        }
    }

    private void showPlayerTransactions(int playerDbId) {
        AdvancedButton back = actionButton(t().get("tc.wallet.back", uiPlayer), () -> {
            playerTransactionDetailDbId = null;
            rebuild();
        });
        back.setPosition(12, 12, false);
        back.setSize(120, 34, false);
        body.addChild(back);
        List<WalletTransaction> transactions;
        try {
            transactions = service.listLatestTransactions(playerDbId, 100);
        } catch (SQLException ex) {
            Wallet.logger().error("Failed to render player transactions: " + ex.getMessage());
            body.addChild(message(t().get("tc.wallet.err.load.transactions", uiPlayer)));
            return;
        }
        if (transactions.isEmpty()) {
            body.addChild(message(t().get("tc.wallet.empty.transactions", uiPlayer)));
            return;
        }
        TableScrollView table = new TableScrollView(Arrays.asList(
                t().get("tc.wallet.col.amount", uiPlayer), t().get("tc.wallet.col.currency", uiPlayer),
                t().get("tc.wallet.col.source", uiPlayer), t().get("tc.wallet.col.reason", uiPlayer),
                t().get("tc.wallet.col.date", uiPlayer), t().get("tc.wallet.col.actions", uiPlayer)),
                Arrays.asList(11f, 16f, 17f, 30f, 18f, 8f));
        table.setPosition(12, 56, false);
        table.style.width.set(98, Unit.Percent);
        table.setScrollBodyHeight(330f);
        for (WalletTransaction tx : transactions) {
            table.addRow(new TableRow(new ArrayList<>(Arrays.asList(cell(formatDelta(tx.getDelta()), 11f),
                    cell(tx.getCurrency().getIdentifier(), 16f), cell(tx.getPluginIdentifier(), 17f),
                    cell(tx.getReason(), 30f), cell(dateFormat.format(new Date(tx.getCreatedAt())), 18f),
                    reversalAction(tx, 8f)))));
        }
        body.addChild(table.getRoot());
    }

    private void showSystemAccounts() {
        if (!uiPlayer.isAdmin()) return;
        activeWalletTab = "systemAccounts";
        body.removeAllChilds();
        if (systemAccountDetailId != null) {
            showSystemAccountTransactions(systemAccountDetailId);
            return;
        }

        UITextField search = new UITextField(systemAccountSearch);
        search.setPivot(Pivot.UpperLeft);
        search.setPosition(12, 12, false);
        search.setSize(360, 34, false);
        search.setMaxCharacters(120);
        search.setBackgroundColor(WalletTheme.color("wallet.search.background", 0x050505C6));
        search.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        search.setBorder(1);
        search.setBorderColor(WalletTheme.color("wallet.search.border", 0xF2BF3F75));
        body.addChild(search);

        AdvancedButton searchButton = actionButton(t().get("tc.wallet.search", uiPlayer), () ->
                search.getCurrentText(uiPlayer, value -> {
                    systemAccountSearch = value == null ? "" : value.trim();
                    systemAccountOffset = 0;
                    rebuild();
                }));
        searchButton.setPosition(382, 12, false);
        searchButton.setSize(120, 34, false);
        body.addChild(searchButton);

        SystemAccountsResult accounts = service.listSystemAccounts(systemAccountSearch, systemAccountOffset,
                SYSTEM_ACCOUNT_PAGE_SIZE);
        if (!accounts.success) {
            body.addChild(message(t().get("tc.wallet.err.load.system.accounts", uiPlayer)));
            return;
        }
        if (accounts.accounts.isEmpty()) {
            body.addChild(message(t().get("tc.wallet.empty.system.accounts", uiPlayer)));
            return;
        }

        TableScrollView table = new TableScrollView(
                Arrays.asList(t().get("tc.wallet.col.account.id", uiPlayer),
                        t().get("tc.wallet.col.account", uiPlayer),
                        t().get("tc.wallet.col.type", uiPlayer), t().get("tc.wallet.col.source", uiPlayer),
                        t().get("tc.wallet.col.status", uiPlayer), t().get("tc.wallet.col.amount", uiPlayer),
                        t().get("tc.wallet.col.actions", uiPlayer)),
                Arrays.asList(29f, 15f, 10f, 14f, 10f, 8f, 14f));
        table.setPosition(12, 56, false);
        table.style.width.set(98, Unit.Percent);
        table.setScrollBodyHeight(300f);
        for (SystemAccount account : accounts.accounts) {
            table.addRow(new TableRow(new ArrayList<>(Arrays.asList(
                    cell(account.getAccountId(), 29f), cell(account.getDisplayName(), 15f),
                    cell(account.getAccountType(), 10f), cell(account.getOwnerPlugin(), 14f),
                    cell(account.getStatus(), 10f), cell(systemBalanceSummary(account.getAccountId()), 8f),
                    new TableCell(detailButton(account.getAccountId()), 14f)))));
        }
        body.addChild(table.getRoot());

        int page = systemAccountOffset / SYSTEM_ACCOUNT_PAGE_SIZE + 1;
        int pages = Math.max(1, (accounts.total + SYSTEM_ACCOUNT_PAGE_SIZE - 1) / SYSTEM_ACCOUNT_PAGE_SIZE);
        if (pages <= 1) return;
        UILabel pageLabel = new UILabel(t().get("tc.wallet.page", uiPlayer)
                .replace("PH_PAGES", Integer.toString(pages)).replace("PH_PAGE", Integer.toString(page)));
        pageLabel.setPivot(Pivot.UpperCenter);
        pageLabel.setPosition(50, 0, true);
        pageLabel.style.top.set(398, Unit.Pixel);
        pageLabel.setSize(180, 32, false);
        pageLabel.setTextAlign(TextAnchor.MiddleCenter);
        pageLabel.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        body.addChild(pageLabel);
        if (systemAccountOffset > 0) {
            AdvancedButton previous = actionButton("<", () -> {
                systemAccountOffset = Math.max(0, systemAccountOffset - SYSTEM_ACCOUNT_PAGE_SIZE);
                rebuild();
            });
            previous.setTextTooltip(t().get("tc.tooltip.previous_page", uiPlayer));
            previous.setPosition(38, 0, true);
            previous.style.top.set(398, Unit.Pixel);
            body.addChild(previous);
        }
        if (systemAccountOffset + SYSTEM_ACCOUNT_PAGE_SIZE < accounts.total) {
            AdvancedButton next = actionButton(">", () -> {
                systemAccountOffset += SYSTEM_ACCOUNT_PAGE_SIZE;
                rebuild();
            });
            next.setTextTooltip(t().get("tc.tooltip.next_page", uiPlayer));
            next.setPosition(62, 0, true);
            next.style.top.set(398, Unit.Pixel);
            body.addChild(next);
        }
    }

    private void showSystemAccountTransactions(String accountId) {
        showSystemAccountTransactions(accountId, true);
    }

    private void showSystemAccountTransactions(String accountId, boolean adminActions) {
        if (adminActions && !uiPlayer.isAdmin()) return;
        if (!adminActions && !canViewFactionLog()) return;
        AdvancedButton back = actionButton(t().get("tc.wallet.back", uiPlayer), () -> {
            systemAccountDetailId = null;
            rebuild();
        });
        back.setPosition(12, 12, false);
        back.setSize(120, 34, false);
        body.addChild(back);

        SystemAccountTransactionsResult result = service.systemAccountTransactions(accountId, 100);
        if (!result.success || result.transactions.isEmpty()) {
            body.addChild(message(t().get(result.success ? "tc.wallet.empty.system.transactions"
                    : "tc.wallet.err.load.transactions", uiPlayer)));
            return;
        }
        TableScrollView table = new TableScrollView(
                Arrays.asList(t().get("tc.wallet.col.amount", uiPlayer),
                        t().get("tc.wallet.col.currency", uiPlayer), t().get("tc.wallet.col.source", uiPlayer),
                        t().get("tc.wallet.col.reason", uiPlayer), t().get("tc.wallet.col.date", uiPlayer),
                        t().get("tc.wallet.col.actions", uiPlayer)),
                Arrays.asList(11f, 16f, 17f, 30f, 18f, 8f));
        table.setPosition(12, 56, false);
        table.style.width.set(98, Unit.Percent);
        table.setScrollBodyHeight(330f);
        for (SystemAccountTransaction tx : result.transactions) {
            List<TableCell> cells = new ArrayList<>(Arrays.asList(cell(formatDelta(tx.getDelta()), 11f),
                    cell(tx.getCurrency().getIdentifier(), 16f), cell(tx.getPluginIdentifier(), 17f),
                    cell(tx.getReason(), 30f), cell(dateFormat.format(new Date(tx.getCreatedAt())), 18f)));
            cells.add(adminActions ? reversalAction(tx, 8f) : cell("", 8f));
            table.addRow(new TableRow(cells));
        }
        body.addChild(table.getRoot());
    }

    private String systemBalanceSummary(String accountId) {
        SystemAccountBalancesResult result = service.systemAccountBalances(accountId);
        if (!result.success || result.balances.isEmpty()) return "0";
        StringBuilder summary = new StringBuilder();
        for (SystemAccountBalance balance : result.balances) {
            if (summary.length() > 0) summary.append(", ");
            summary.append(balance.getBalance()).append(' ').append(balance.getCurrency().getIdentifier());
        }
        return summary.toString();
    }

    private AdvancedButton detailButton(String accountId) {
        AdvancedButton button = actionButton(t().get("tc.wallet.system.transactions", uiPlayer), () -> {
            systemAccountDetailId = accountId;
            rebuild();
        });
        button.setSize(112, 24, false);
        return button;
    }

    private AdvancedButton playerDetailButton(int playerDbId) {
        AdvancedButton button = actionButton(t().get("tc.wallet.system.transactions", uiPlayer), () -> {
            playerTransactionDetailDbId = playerDbId;
            rebuild();
        });
        button.setSize(112, 24, false);
        return button;
    }

    private AdvancedButton actionButton(String text, Runnable action) {
        AdvancedButton button = AdvancedButtonFactory.defaultButton(text, event -> action.run());
        button.setPivot(Pivot.UpperLeft);
        button.setSize(42, 28, false);
        button.setBorderEdgeRadius(3, false);
        return button;
    }


    private OZUIElement balanceCard(WalletBalance balance) {
        WalletCurrency currency = balance.getCurrency();
        OZUIElement card = new OZUIElement();
        card.setPivot(Pivot.UpperLeft);
        card.setSize(280, 124, false);
        card.setMargin(10f);
        WalletTheme.applyBackground(card, "wallet.card.background", 0x23211EEA);
        card.setBorder(1);
        card.setBorderColor(WalletTheme.color("wallet.card.border", 0xF2BF3F42));
        card.setBorderEdgeRadius(6, false);

        OZUIElement icon = new OZUIElement();
        icon.setPivot(Pivot.UpperLeft);
        icon.setPosition(16, 18, false);
        icon.setSize(54, 54, false);
        icon.style.backgroundImage.set(CurrencyIcons.asset(uiPlayer, currency.getIconKey()));
        icon.style.backgroundImageScaleMode.set(ScaleMode.ScaleToFit);
        card.addChild(icon);

        UILabel name = new UILabel(currency.getName());
        name.setPivot(Pivot.UpperLeft);
        name.setPosition(82, 14, false);
        name.style.width.set(178, Unit.Pixel);
        name.style.height.set(24, Unit.Pixel);
        name.setFont(Font.DefaultBold);
        name.setFontSize(17);
        name.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        name.setTextAlign(TextAnchor.MiddleLeft);
        name.setTextWrap(false);
        card.addChild(name);

        String sourceText = t().get("tc.wallet.source.prefix", uiPlayer)
                .replace("PH_SOURCE", currency.getPluginIdentifier());
        if (currency.isDefaultCurrency()) {
            sourceText += " " + t().get("tc.wallet.default.currency.hint", uiPlayer);
        }
        UILabel source = new UILabel(sourceText);
        source.setPivot(Pivot.UpperLeft);
        source.setPosition(82, 43, false);
        source.style.width.set(178, Unit.Pixel);
        source.style.height.set(38, Unit.Pixel);
        source.setFont(Font.Default);
        source.setFontSize(13);
        source.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        source.setTextAlign(TextAnchor.MiddleLeft);
        source.setTextWrap(true);
        card.addChild(source);

        UILabel amount = new UILabel(balance.getBalance() + " " + currency.getIdentifier());
        amount.setPivot(Pivot.UpperLeft);
        amount.setPosition(82, 86, false);
        // amount.style.position.set(Position.Absolute);
        // amount.style.right.set(18, Unit.Pixel);
        // amount.style.bottom.set(16, Unit.Pixel);
        amount.style.width.set(178, Unit.Pixel);
        amount.style.height.set(30, Unit.Pixel);
        // amount.setBackgroundColor(0,0,0,1);
        amount.setFont(Font.DefaultBold);
        amount.setFontSize(20);
        amount.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        amount.setTextAlign(TextAnchor.MiddleRight);
        amount.setTextWrap(false);
        card.addChild(amount);

        return card;
    }

    private TableCell cell(String text, float width) {
        UILabel label = new UILabel(text == null ? "" : text);
        label.setFont(Font.Default);
        label.setFontSize(13);
        label.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        label.setTextWrap(false);
        label.setTextAlign(TextAnchor.MiddleLeft);
        return new TableCell(label, width);
    }

    private TableCell reversalAction(WalletTransaction transaction, float width) {
        AdvancedButton button = actionButton("↶", () -> uiPlayer.showMessageBox(MessageBoxButtons.Yes_No,
                t().get("tc.wallet.reverse.title", uiPlayer),
                t().get("tc.wallet.reverse.confirm", uiPlayer).replace("PH_TRANSACTION", Long.toString(transaction.getId())),
                0, answer -> {
                    if (answer != 0) return;
                    var result = service.reverseTransaction(transaction.getId());
                    if (result.success) uiPlayer.showSuccessMessageBox(t().get("tc.wallet.reverse.title", uiPlayer),
                            t().get("tc.wallet.reverse.success", uiPlayer));
                    else uiPlayer.showErrorMessageBox(t().get("tc.wallet.reverse.title", uiPlayer),
                            result.errorCode == WalletErrorCode.IDEMPOTENCY_CONFLICT
                                    ? t().get("tc.wallet.reverse.already.reversed", uiPlayer) : result.message);
                    rebuild();
                }));
        button.setTextTooltip(t().get("tc.wallet.reverse.title", uiPlayer));
        button.setSize(28, 24, false);
        return new TableCell(button, width);
    }

    private TableCell reversalAction(SystemAccountTransaction transaction, float width) {
        AdvancedButton button = actionButton("↶", () -> uiPlayer.showMessageBox(MessageBoxButtons.Yes_No,
                t().get("tc.wallet.reverse.title", uiPlayer),
                t().get("tc.wallet.reverse.confirm", uiPlayer).replace("PH_TRANSACTION", Long.toString(transaction.getId())),
                0, answer -> {
                    if (answer != 0 || !uiPlayer.isAdmin()) return;
                    var result = service.reverseSystemTransaction(transaction.getId());
                    if (result.success) uiPlayer.showSuccessMessageBox(t().get("tc.wallet.reverse.title", uiPlayer),
                            t().get("tc.wallet.reverse.success", uiPlayer));
                    else uiPlayer.showErrorMessageBox(t().get("tc.wallet.reverse.title", uiPlayer), result.message);
                    rebuild();
                }));
        button.setTextTooltip(t().get("tc.wallet.reverse.title", uiPlayer));
        button.setSize(28, 24, false);
        return new TableCell(button, width);
    }

    private UILabel message(String text) {
        UILabel label = new UILabel(text);
        label.setPivot(Pivot.MiddleCenter);
        label.setPosition(50, 50, true);
        label.setFont(Font.DefaultBold);
        label.setFontSize(18);
        label.setFontColor(WalletTheme.color("wallet.text", 0xFFFFFFFF));
        label.setTextAlign(TextAnchor.MiddleCenter);
        return label;
    }

    private String formatDelta(long delta) {
        return delta > 0 ? "+" + delta : Long.toString(delta);
    }

    private String playerName(int playerDbId) {
        String name = Server.getLastKnownPlayerName(playerDbId);
        return name == null || name.isBlank() ? "#" + playerDbId : name;
    }

    private String playerName(int playerDbId, Map<Integer, PlayerRecord> playerRecords) {
        String serverName = Server.getLastKnownPlayerName(playerDbId);
        if (serverName != null && !serverName.isBlank()) {
            return serverName;
        }
        PlayerRecord record = playerRecords.get(playerDbId);
        if (record != null && record.name != null && !record.name.isBlank()) {
            return record.name;
        }
        return "#" + playerDbId;
    }
}
