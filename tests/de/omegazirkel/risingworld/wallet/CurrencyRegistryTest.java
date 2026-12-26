package de.omegazirkel.risingworld.wallet;

import static org.junit.Assert.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CurrencyRegistryTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private CurrencyRegistry open(WalletDatabase db) throws Exception {
        return new CurrencyRegistry(db, "OZ - Wallet", folder.getRoot().toPath().resolve("settings.Test.json"),
                key -> key.startsWith("coin-"));
    }

    @Test public void initialSetupAndEditsProtectExistingReferences() throws Exception {
        var root = folder.getRoot().toPath();
        Files.copy(Path.of("src/currency.default.json"), root.resolve("currency.default.json"));
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            var db = new WalletDatabase(connection);
            var registry = open(db);
            var service = new WalletService(db);
            assertEquals("RWC", service.refreshDefault().getIdentifier());
            assertEquals(3, db.listCurrencies().size());
            assertTrue(service.deposit(42, 19, "seed", "OZSC", "test").success);
            assertThrows(SQLException.class, () -> registry.edit("OZSC", null, null, null, false));
            assertThrows(SQLException.class, () -> registry.edit("OZSC", "NEW", "New", "coin-default", false));
            registry.edit("OZGC", "OZGC", "Gold", "coin-default", true);
            assertEquals("OZGC", service.refreshDefault().getIdentifier());
            assertEquals(1, db.listCurrencies().stream().filter(WalletCurrency::isDefaultCurrency).count());
            assertEquals(19, db.getBalance(42, "OZSC"));
            assertEquals("RWC", open(db).baseline());
            assertEquals("Gold", db.findCurrency("OZGC").orElseThrow().getName());
            registry.edit(null, "temp", "Temporary", "coin-default", false);
            registry.edit("TEMP", "NEW", "Renamed", "coin-default", false);
            registry.edit("NEW", null, null, null, false);
            assertFalse(db.findCurrency("NEW").isPresent());
            assertThrows(IllegalArgumentException.class, () -> registry.edit("OZGC", null, null, null, false));
            assertThrows(IllegalArgumentException.class, () -> registry.edit(null, "rwc", "Duplicate", "coin-default", true));
            assertFalse(service.deposit(42, 10, "bad", "INVALID", "test").success);
            assertEquals(0, db.getBalance(42, "OZGC"));
        }
    }

    @Test public void changingDefaultDoesNotRepeatOrConvertAnnualCapital() throws Exception {
        var root = folder.getRoot().toPath();
        Files.copy(Path.of("src/currency.default.json"), root.resolve("currency.default.json"));
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            var db = new WalletDatabase(connection);
            var registry = open(db);
            var wallet = new WalletService(db);
            assertTrue(wallet.createSystemAccount("world::test", "WORLD", "World", "OZ - Wallet").success);
            var treasury = new WorldTreasuryService(wallet, "OZ - Wallet");
            assertTrue(treasury.reconcile("world::test", 1, 2.5f, 30, wallet.refreshDefault().getIdentifier(), 250).success);
            registry.edit("OZSC", "OZSC", "Silver", "coin-omega-silver", true);
            for (int year : new int[]{1, 2, 2})
                assertTrue(treasury.reconcile("world::test", year, 2.5f, 30, wallet.refreshDefault().getIdentifier(), 300).success);
            assertEquals(250, db.getSystemBalance("world::test", "RWC"));
            assertEquals(300, db.getSystemBalance("world::test", "OZSC"));
        }
    }

    @Test public void invalidWorldFilesNeverRedirectPayments() throws Exception {
        var root = folder.getRoot().toPath();
        var file = root.resolve("currency.Test.json");
        var defaults = Files.readString(Path.of("src/currency.default.json"));
        Files.writeString(file, defaults);
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            var db = new WalletDatabase(connection);
            open(db);
            for (String invalid : java.util.List.of(defaults.replace("true", "false"),
                    defaults.replace("OZSC", "RWC"), defaults.replace("true", "\"true\""),
                    defaults.replace("OZSC", "OTH"), defaults.replace("coin-default", "unknown"),
                    defaults.replace("coin-omega-gold\"", "coin-omega-gold\", \"default\": true"))) {
                Files.writeString(file, invalid);
                assertThrows(Exception.class, () -> open(db));
                assertEquals(invalid, Files.readString(file));
                assertEquals("RWC", new WalletService(db).refreshDefault().getIdentifier());
                assertEquals(3, db.listCurrencies().size());
            }
        }
    }

    @Test public void legacyReopenPreservesHistoryExternalRegistrationAndFile() throws Exception {
        var root = folder.getRoot().toPath();
        var file = root.resolve("currency.Test.json");
        var settings = root.resolve("settings.Test.json");
        Files.writeString(settings, """
                {"defaultCurrency":{"identifier":"ozc","name":"Old","icon":"icon-ki-coin-omega-gold"},
                 "welcomeBonus":{"amount":"12"}}
                """);
        String url = "jdbc:sqlite:" + root.resolve("wallet.db");
        try (var connection = DriverManager.getConnection(url)) {
            var db = new WalletDatabase(connection);
            var service = new WalletService(db);
            assertTrue(service.registerCurrency("OZC", "Old", "coin-default", "OZ - Wallet", true).success);
            assertTrue(service.registerCurrency("GPSTP", "Token", "coin-gps-token", "OZ - GPS").success);
            assertTrue(service.deposit(1, 200, "legacy", "OZC", "test").success);
            var registry = open(db);
            assertFalse(Files.readString(settings).contains("defaultCurrency"));
            assertTrue(Files.readString(settings).contains("12"));
            assertEquals("coin-omega-gold", db.findCurrency("OZC").orElseThrow().getIconKey());
            registry.edit(null, "NEW", "New", "coin-default", true);
        }
        String before = Files.readString(file);
        try (var connection = DriverManager.getConnection(url)) {
            var db = new WalletDatabase(connection);
            assertEquals("OZC", open(db).baseline());
            assertEquals(before, Files.readString(file));
            assertEquals(200, db.getBalance(1, "OZC"));
            assertTrue(db.findCurrency("GPSTP").isPresent());
            assertEquals("NEW", new WalletService(db).refreshDefault().getIdentifier());
            try (var statement = connection.createStatement();
                    var rows = statement.executeQuery("SELECT currency_identifier,delta FROM wallet_transactions")) {
                assertTrue(rows.next());
                assertEquals("OZC", rows.getString(1));
                assertEquals(200, rows.getLong(2));
                assertFalse(rows.next());
            }
            var registry = open(db);
            Files.writeString(file, "{}");
            assertThrows(IOException.class, () -> registry.edit(null, "X", "X", "coin-default", true));
            assertFalse(db.findCurrency("X").isPresent());
            assertTrue(db.findCurrency("NEW").orElseThrow().isDefaultCurrency());
            assertThrows(Exception.class, () -> open(db));
            assertEquals("{}", Files.readString(file));
            Files.delete(file);
            assertThrows(IOException.class, () -> open(db));
        }
    }
}
