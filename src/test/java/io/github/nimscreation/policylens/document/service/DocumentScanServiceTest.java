package io.github.nimscreation.policylens.document.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocumentScanServiceTest {
    private DocumentScanService scanner(String answer) throws Exception {
        byte[] pdf;
        try (var document = new PDDocument(); var out = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.addPage(new PDPage());
            document.save(out);
            pdf = out.toByteArray();
        }
        var storage = mock(ClaimDocumentContentService.class);
        when(storage.findContent("demo",1L)).thenReturn(Optional.of(
                new ClaimDocumentContentService.DocumentContent("scan.pdf", pdf.length, () -> new ByteArrayInputStream(pdf))));
        ChatModel fixture = prompt -> {
            var attachment = prompt.getUserMessage().getMedia().getFirst();
            assertEquals("application/pdf", attachment.getMimeType().toString());
            try (var submitted = Loader.loadPDF(attachment.getDataAsByteArray())) {
                assertEquals(1, submitted.getNumberOfPages());
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
        };
        return new DocumentScanService(storage,ChatClient.builder(fixture));
    }

    @Test
    void sendsOnePageAsMediaAndIdentifiesMissingFields() throws Exception {
        var output = scanner("{\"amountInr\":24800,\"billNumber\":null}").scan("demo",1,2);
        assertEquals(new BigDecimal("24800"), output.fields().amountInr());
        assertEquals(2, output.pageNumber());
        assertEquals(List.of("billNumber"), output.missingFields());
    }

    @Test
    void rejectsInvalidAmountsAndPages() throws Exception {
        var service = scanner("{\"amountInr\":-3,\"billNumber\":null}");
        assertEquals(502, assertThrows(ResponseStatusException.class, () -> service.scan("demo",1,1)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.scan("demo",1,3)).getStatusCode().value());
    }

    @Test
    void blankPageFallsBackAndFlagsConflictingCharges() throws Exception {
        var output = scanner("""
                {"amountInr":13500,"billNumber":"HB-01","lineAmounts":[8000,3500,1000]}
                """).scan("demo", 1, 1, VerifiedAmounts.Role.BILL);
        assertEquals("GEMINI", output.source());
        assertEquals("MISMATCH", output.sumCheck());
    }

    @Test
    void validatesPaiseAndRequiresEvidence() {
        assertTrue(VerifiedAmounts.valid(new BigDecimal("28.40")));
        assertFalse(VerifiedAmounts.valid(new BigDecimal("0.001")));
        assertFalse(VerifiedAmounts.valid(BigDecimal.ZERO));
        assertFalse(VerifiedAmounts.valid(null));
        assertEquals("MATCH", new DocumentScanService.Reading("A1", new BigDecimal("23"),
                List.of(BigDecimal.TEN, new BigDecimal("13.00"))).sumCheck());
        assertEquals("NOT_CHECKED", new DocumentScanService.Reading(null, null, null).sumCheck());
    }

    @Test
    void attachesPhotoOnceAndPreservesAbstention() throws Exception {
        var out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 8,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg", out);
        var bytes = out.toByteArray();
        var storage = mock(ClaimDocumentContentService.class);
        when(storage.findContent("demo", 2L)).thenReturn(Optional.of(
                new ClaimDocumentContentService.DocumentContent("bill.jpg", bytes.length,
                        () -> new ByteArrayInputStream(bytes))));
        ChatModel model = prompt -> {
            var media = prompt.getUserMessage().getMedia();
            assertEquals(1, media.size());
            assertEquals("image/jpeg", media.getFirst().getMimeType().toString());
            assertArrayEquals(bytes, media.getFirst().getDataAsByteArray());
            return new ChatResponse(List.of(new Generation(new AssistantMessage("""
                    {"billNumber":null,"amountInr":null,"lineAmounts":[]}
                    """))));
        };
        var scanner = new DocumentScanService(storage, ChatClient.builder(model));
        assertEquals(List.of("billNumber", "amountInr"),
                scanner.scan("demo", 2, 1, VerifiedAmounts.Role.BILL).missingFields());
        assertThrows(ResponseStatusException.class, () -> scanner.scan("demo", 2, 2));
    }
}
