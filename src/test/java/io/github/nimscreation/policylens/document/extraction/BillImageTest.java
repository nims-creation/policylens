package io.github.nimscreation.policylens.document.extraction;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BillImageTest {
    @Test
    void acceptsPhotosAndRejectsDisguisedFiles() throws Exception {
        for (String type : new String[]{"jpeg", "png"}) {
            var output = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), type, output);
            var bytes = output.toByteArray();
            BillImage.validate(bytes, BillImage.mime("bill." + type));
            assertThrows(IllegalArgumentException.class, () ->
                    BillImage.validate(bytes, type.equals("jpeg") ? "image/png" : "image/jpeg"));
        }
        assertEquals("image/jpeg", BillImage.mime("bill.JPG"));
        assertThrows(IllegalArgumentException.class, () -> BillImage.validate(new byte[8], "image/png"));
    }
}
