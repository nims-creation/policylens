package io.github.nimscreation.policylens.document.extraction;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

public final class BillImage {
    private BillImage() {}

    public static String mime(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        return null;
    }

    public static void validate(byte[] bytes, String mime) {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("Invalid photo");
            var reader = readers.next();
            try {
                if (!mime.equalsIgnoreCase("image/" + reader.getFormatName())) {
                    throw new IllegalArgumentException("Photo type does not match extension");
                }
                reader.setInput(input);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000) {
                    throw new IllegalArgumentException("Photo exceeds 16 megapixels");
                }
                reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Unreadable photo", ex);
        }
    }
}
