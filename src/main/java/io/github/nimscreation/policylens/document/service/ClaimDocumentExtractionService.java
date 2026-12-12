package io.github.nimscreation.policylens.document.service;

import io.github.nimscreation.policylens.document.extraction.BillImage;
import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor;
import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor.PageText;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

@Service
public class ClaimDocumentExtractionService {

    private final ClaimDocumentContentService contentService;
    private final PdfTextExtractor pdfTextExtractor;

    public ClaimDocumentExtractionService(ClaimDocumentContentService contentService, PdfTextExtractor pdfTextExtractor) {
        this.contentService = contentService;
        this.pdfTextExtractor = pdfTextExtractor;
    }

    public Optional<List<PageText>> extract(String claimReference, Long documentId)
            throws Exception {

        var content = contentService.findContent(claimReference, documentId);
        if (content.isEmpty()) {
            return Optional.empty();
        }

        var document = content.get();
        if (BillImage.mime(document.originalFilename()) != null) return Optional.of(List.of());
        byte[] pdfBytes;

        try (InputStream source = document.openStream().call()) {
            pdfBytes = source.readNBytes(Math.toIntExact(document.fileSizeBytes()));
            if (pdfBytes.length != document.fileSizeBytes() || source.read() != -1) {
                throw new IOException("Stored file size differs from document metadata");
            }
        }

        try {
            return Optional.of(pdfTextExtractor.extract(pdfBytes));
        } catch (IOException error) {
            throw new UnreadablePdfException(error);
        }
    }

    public static class UnreadablePdfException extends RuntimeException {

        public UnreadablePdfException(IOException cause) {
            super("Could not extract text from this PDF", cause);
        }
    }
}