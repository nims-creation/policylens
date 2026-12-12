package io.github.nimscreation.policylens.document.extraction;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfTextExtractor {

    public List<PageText> extract(byte[] pdfBytes) throws IOException {
        return extract(pdfBytes, true);
    }

    public List<PageText> extract(byte[] pdfBytes, boolean sortByPosition) throws IOException {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new IllegalArgumentException("PDF content is required");
        }

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(sortByPosition);

            int pageCount = document.getNumberOfPages();
            List<PageText> pages = new ArrayList<>(pageCount);

            for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
                stripper.setStartPage(pageNumber);
                stripper.setEndPage(pageNumber);

                String text = stripper.getText(document).strip();
                pages.add(new PageText(pageNumber, text));
            }

            return List.copyOf(pages);
        }
    }

    public record PageText(int pageNumber, String text) {
    }
}