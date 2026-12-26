package de.omegazirkel.risingworld.wallet.ui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageInputStream;

import de.omegazirkel.risingworld.Wallet;
import de.omegazirkel.risingworld.tools.ui.AssetManager;
import net.risingworld.api.assets.TextureAsset;
import net.risingworld.api.objects.Player;

/** Custom keys are generated on the server and never contain a client-supplied path. */
public final class CurrencyIcons {
    static final long MAX_BYTES = 5 * 1024 * 1024;
    private static final Pattern CUSTOM = Pattern.compile("wallet-custom-[0-9a-f]{32}");

    private CurrencyIcons() {}

    static TextureAsset asset(Player player, String key) {
        var icon = AssetManager.getIcon(player, key);
        return icon == null ? AssetManager.getIcon(player, "coin-default") : icon;
    }

    static Path directory(Wallet plugin) {
        return Path.of(plugin.getPath()).resolve("currency-icons");
    }

    public static boolean isValid(Wallet plugin, String key) {
        if (key == null || !CUSTOM.matcher(key).matches()) return false;
        try {
            decode(directory(plugin).resolve(key + ".png"));
            return true;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    public static void load(Wallet plugin, String key) {
        if (!isValid(plugin, key)) return;
        try {
            byte[] png = Files.readAllBytes(directory(plugin).resolve(key + ".png"));
            AssetManager.loadIcon(key, TextureAsset.load(png));
        } catch (IOException | RuntimeException ex) {
            Wallet.logger().error("Cannot load currency icon " + key + ": " + ex.getMessage());
        }
    }

    static byte[] decode(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_BYTES) {
            throw new IOException("Invalid icon file");
        }
        try (var input = new FileImageInputStream(file.toFile())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unrecognized image");
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("PNG") && !format.equalsIgnoreCase("JPEG")) {
                    throw new IOException("Unsupported image format");
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 512 || height > 512) {
                    throw new IOException("Invalid image dimensions");
                }
                BufferedImage image = reader.read(0);
                if (image == null || image.getWidth() != width || image.getHeight() != height) {
                    throw new IOException("Invalid image data");
                }
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "png", output)) throw new IOException("PNG encoder unavailable");
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        }
    }

    static String persist(Path directory, byte[] png) throws IOException {
        String key = "wallet-custom-" + UUID.randomUUID().toString().replace("-", "");
        Path target = directory.resolve(key + ".png");
        Files.createDirectories(directory);
        Files.write(target, png, StandardOpenOption.CREATE_NEW);
        return key;
    }
}
