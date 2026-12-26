package de.omegazirkel.risingworld.wallet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import de.omegazirkel.risingworld.tools.settings.JsonSettingsFile;

/** The world file owns managed metadata. SQLite protects durable identities and the migration baseline. */
public final class CurrencyRegistry {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    record Entry(String code, String name, String icon, @SerializedName("default") boolean primary) {}
    record Config(List<Entry> currencies) {}

    private final WalletDatabase database;
    private final String owner;
    private final Path file;
    private final Predicate<String> validIcon;
    private List<Entry> entries;
    private String previousFile;
    private String baseline;

    public CurrencyRegistry(WalletDatabase database, String owner, Path settings, Predicate<String> validIcon)
            throws IOException, SQLException {
        this.database = database;
        this.owner = owner;
        this.validIcon = validIcon;
        file = settings.resolveSibling(settings.getFileName().toString().replaceFirst("^settings", "currency"));
        if (file.equals(settings) || file.endsWith("currency.default.json"))
            throw new IOException("Missing distinct world settings path");
        var legacy = JsonSettingsFile.loadFlat(settings);
        String old = WalletService.normalizeCurrencyIdentifier(legacy.get("defaultCurrency.identifier"));
        if (old == null && legacy.keySet().stream().anyMatch(k -> k.startsWith("defaultCurrency.")))
            throw new IOException("Incomplete legacy currency settings");
        boolean create = Files.notExists(file);
        var stored = database.listCurrencies();
        if (create && database.hasRegistry()) throw new IOException("Missing previously initialized currency file");
        List<Entry> initial = new ArrayList<>();
        if (create && (old != null || !stored.isEmpty())) {
            for (var c : stored) {
                if (owner.equals(c.getPluginIdentifier()) && !c.getIdentifier().equals(old))
                    initial.add(new Entry(c.getIdentifier(), c.getName(), c.getIconKey(), old == null && c.isDefaultCurrency()));
            }
            if (old != null) initial.add(new Entry(old, legacy.getOrDefault("defaultCurrency.name", "Omega Zirkel Coin"),
                    legacy.getOrDefault("defaultCurrency.icon", "coin-omega-gold").replaceFirst("^icon-ki-coin-", "coin-"), true));
        } else {
            String content = Files.readString(create ? file.resolveSibling("currency.default.json") : file);
            if (!create) previousFile = content;
            initial.addAll(parse(content));
        }
        if (old != null && initial.stream().noneMatch(c -> old.equals(c.code())))
            throw new IOException("World configuration omits legacy currency " + old);
        apply(initial, null, old, create);
        if (legacy.keySet().removeIf(k -> k.startsWith("defaultCurrency.")))
            JsonSettingsFile.writeFlatAtomically(settings, legacy);
    }

    // Gson record conversion alone coerces strings and permits duplicate fields.
    private static List<Entry> parse(String json) throws IOException {
        var entries = new ArrayList<Entry>();
        try (var reader = new JsonReader(new java.io.StringReader(json))) {
            reader.beginObject();
            if (!"currencies".equals(reader.nextName())) throw new IOException("Expected currencies");
            reader.beginArray();
            while (reader.hasNext()) {
                reader.beginObject();
                var fields = new java.util.HashMap<String, String>();
                boolean primary = false;
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (fields.containsKey(key)) throw new IOException("Duplicate field " + key);
                    if ("default".equals(key)) {
                        primary = reader.nextBoolean();
                        fields.put(key, Boolean.toString(primary));
                    } else if (List.of("code", "icon", "name").contains(key) && reader.peek() == JsonToken.STRING) {
                        fields.put(key, reader.nextString());
                    } else throw new IOException("Invalid currency field " + key);
                }
                reader.endObject();
                if (!fields.keySet().containsAll(List.of("code", "name", "icon")))
                    throw new IOException("Incomplete currency entry");
                entries.add(new Entry(fields.get("code"), fields.get("name"), fields.get("icon"), primary));
            }
            reader.endArray();
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing registry data");
        }
        return entries;
    }

    public String baseline() { return baseline; }

    public synchronized void edit(String original, String code, String name, String icon, boolean primary)
            throws IOException, SQLException {
        String id = WalletService.normalizeCurrencyIdentifier(code);
        if (original != null && entries.stream().noneMatch(c -> original.equals(c.code())))
            throw new IllegalArgumentException("Unmanaged currency");
        var next = new ArrayList<Entry>();
        for (var c : entries) {
            if (!c.code().equals(original))
                next.add(primary && c.primary() ? new Entry(c.code(), c.name(), c.icon(), false) : c);
        }
        if (id != null) {
            if (!id.equals(original) && !id.matches("[A-Z0-9_-]{1,32}"))
                throw new IllegalArgumentException("Invalid code");
            next.add(new Entry(id, name.trim(), icon, primary));
        } else if (original == null || code != null) throw new IllegalArgumentException("Missing code");
        apply(next, Objects.equals(id, original) ? null : original, baseline, true);
    }

    private void apply(List<Entry> next, String remove, String legacy, boolean write)
            throws IOException, SQLException {
        var ids = new HashSet<String>();
        String selected = null;
        for (Entry e : next) {
            if (!e.code().equals(WalletService.normalizeCurrencyIdentifier(e.code())) || !ids.add(e.code())
                    || e.name().isBlank() || e.icon().isBlank() || !validIcon.test(e.icon()))
                throw new IllegalArgumentException("Invalid or duplicate currency " + e.code());
            if (e.primary()) {
                if (selected != null) throw new IllegalArgumentException("Multiple defaults");
                selected = e.code();
            }
        }
        if (selected == null) throw new IllegalArgumentException("Missing default");
        String payload = write ? JSON.toJson(new Config(next)) + "\n" : previousFile;
        baseline = database.applyRegistry(owner, next, remove, legacy == null ? selected : legacy, () -> {
            if (!write) return;
            if (previousFile != null && !previousFile.equals(Files.readString(file)))
                throw new IOException("Currency file changed externally. Reload before editing.");
            Path temp = Files.createTempFile(file.getParent(), "currencies-", ".tmp");
            try {
                Files.writeString(temp, payload);
                if (previousFile == null) Files.move(temp, file);
                else Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        });
        entries = List.copyOf(next);
        previousFile = payload;
    }
}
