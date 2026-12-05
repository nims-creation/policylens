package io.github.nimscreation.policylens.document.extraction;

import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor.PageText;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ClaimFormParser {

    private static final Pattern CLAIMED_AMOUNT = Pattern.compile(
            "^\\h*claimed\\h+amount\\h*:\\h*₹\\h*"
                    + "(?<amount>(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+"
                    + "|[0-9]{1,2}(?:,[0-9]{2})+,[0-9]{3})(?:\\.[0-9]{2})?)"
                    + "\\h*$",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE
    );

    public ClaimFormFields parse(List<PageText> pages) {
        LocatedAmount found = null;

        for (PageText page : pages) {
            Matcher matcher = CLAIMED_AMOUNT.matcher(page.text());

            while (matcher.find()) {
                String numericText = matcher.group("amount").replace(",", "");
                BigDecimal value = new BigDecimal(numericText);

                if (found == null) {
                    found = new LocatedAmount(value, page.pageNumber());
                } else if (found.value().compareTo(value) != 0) {
                    return new ClaimFormFields(Optional.empty());
                }
            }
        }

        return new ClaimFormFields(Optional.ofNullable(found));
    }

    public record ClaimFormFields(Optional<LocatedAmount> claimedAmount) {
    }

    public record LocatedAmount(BigDecimal value, int pageNumber) {
    }
}