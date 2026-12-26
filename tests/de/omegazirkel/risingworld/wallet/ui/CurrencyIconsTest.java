package de.omegazirkel.risingworld.wallet.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CurrencyIconsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void acceptsPngAndJpegAtLimitAndPersistsPngUnderGeneratedKey() throws Exception {
        for (String format : new String[]{"png", "jpeg"}) {
            byte[] png = CurrencyIcons.decode(image(format, 512, 512));
            Path directory = temp.newFolder().toPath();
            String key = CurrencyIcons.persist(directory, png);
            assertTrue(key.matches("wallet-custom-[0-9a-f]{32}"));
            Path saved = directory.resolve(key + ".png");
            assertArrayEquals(png, Files.readAllBytes(saved));
            assertEquals(512, ImageIO.read(saved.toFile()).getWidth());
            assertArrayEquals(png, CurrencyIcons.decode(saved));
        }
    }

    @Test
    public void rejectsWrongContentAndOversizedDimensionsRegardlessOfExtension() throws Exception {
        Path fake = temp.newFile("fake.png").toPath();
        Files.writeString(fake, "not an image");
        assertThrows(IOException.class, () -> CurrencyIcons.decode(fake));
        assertThrows(IOException.class, () -> CurrencyIcons.decode(image("gif", 64, 64)));
        assertThrows(IOException.class, () -> CurrencyIcons.decode(image("png", 513, 1)));
        assertThrows(IOException.class, () -> CurrencyIcons.decode(image("jpeg", 1, 513)));
    }

    private Path image(String format, int width, int height) throws IOException {
        Path file = temp.newFile().toPath();
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        assertTrue(ImageIO.write(image, format, file.toFile()));
        return file;
    }
}
