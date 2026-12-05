package io.github.nimscreation.policylens.document.extraction;

import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor.PageText;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class HospitalBillParser {

    private static final Pattern BILL_NUMBER = Pattern.compile(
            "\\bbill\\s+number\\s*:?\\s*([A-Z0-9]+(?:[-/][A-Z0-9]+)*)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern FINAL_TOTAL = Pattern.compile(
            "\\bfinal\\s+bill\\s+total\\s*:?\\s*₹\\s*"
                    + "([0-9]+(?:,[0-9]+)*(?:\\.[0-9]{2})?)(?![0-9.,])",
            Pattern.CASE_INSENSITIVE
    );

    public BillFields parse(List<PageText> pages) {
        Optional<LocatedText> billNumber = findUniqueMatch(pages, BILL_NUMBER);
        Optional<LocatedAmount> finalAmount = findUniqueMatch(pages, FINAL_TOTAL)
                .map(match -> new LocatedAmount(
                        new BigDecimal(match.value().replace(",", "")),
                        match.pageNumber()));

        return new BillFields(billNumber, finalAmount);
    }

    private Optional<LocatedText> findUniqueMatch(List<PageText> pages, Pattern pattern) {
        LocatedText found = null;

        for (PageText page : pages) {
            Matcher matcher = pattern.matcher(page.text());

            while (matcher.find()) {
                String value = matcher.group(1);
                if (found == null) {
                    found = new LocatedText(value, page.pageNumber());
                } else if (!found.value().equals(value)) {
                    return Optional.empty();
                }
            }
        }

        return Optional.ofNullable(found);
    }

    public record BillFields(
            Optional<LocatedText> billNumber,
            Optional<LocatedAmount> finalAmount
    ) {
    }

    public record LocatedText(String value, int pageNumber) {
    }

    public record LocatedAmount(BigDecimal value, int pageNumber) {
    }
}