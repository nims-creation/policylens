package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.dto.AmountComparisonResponse;
import io.github.nimscreation.policylens.claim.dto.AmountComparisonResponse.AmountEvidence;
import io.github.nimscreation.policylens.claim.dto.AmountComparisonResponse.Status;
import io.github.nimscreation.policylens.document.extraction.ClaimFormParser;
import io.github.nimscreation.policylens.document.extraction.HospitalBillParser;
import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor.PageText;
import io.github.nimscreation.policylens.document.service.ClaimDocumentExtractionService;
import io.github.nimscreation.policylens.document.service.VerifiedAmounts;
import io.github.nimscreation.policylens.document.service.VerifiedAmounts.Role;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class ClaimAmountComparisonService {

    private final ClaimDocumentExtractionService extractionService;
    private final HospitalBillParser billParser;
    private final ClaimFormParser formParser;

    private final VerifiedAmounts amounts;

    public ClaimAmountComparisonService(ClaimDocumentExtractionService extractionService,
            HospitalBillParser billParser, ClaimFormParser formParser, VerifiedAmounts amounts) {
        this.extractionService = extractionService;
        this.billParser = billParser;
        this.formParser = formParser;
        this.amounts = amounts;
    }

    public Optional<AmountComparisonResponse> compare(
            String claimReference, long billDocumentId, long formDocumentId) throws Exception {

        if (billDocumentId <= 0 || formDocumentId <= 0 || billDocumentId == formDocumentId) {
            throw new IllegalArgumentException("Select two distinct, positive document IDs");
        }

        Optional<List<PageText>> billPages = readPages(claimReference, billDocumentId);
        if (billPages.isEmpty()) {
            return Optional.empty();
        }

        Optional<List<PageText>> formPages = readPages(claimReference, formDocumentId);
        if (formPages.isEmpty()) {
            return Optional.empty();
        }

        AmountEvidence bill = billParser.parse(billPages.get()).finalAmount()
                .map(amount -> new AmountEvidence(
                        billDocumentId, amount.pageNumber(), amount.value()))
                .orElseGet(() -> new AmountEvidence(billDocumentId, null, null));

        AmountEvidence form = formParser.parse(formPages.get()).claimedAmount()
                .map(amount -> new AmountEvidence(
                        formDocumentId, amount.pageNumber(), amount.value()))
                .orElseGet(() -> new AmountEvidence(formDocumentId, null, null));

        bill = reviewed(bill, Role.BILL);
        form = reviewed(form, Role.FORM);
        if (bill.value() == null || form.value() == null) {
            return Optional.of(new AmountComparisonResponse(
                    claimReference, Status.NEEDS_REVIEW, bill, form, null));
        }

        BigDecimal difference = form.value().subtract(bill.value());
        Status status = difference.signum() == 0 ? Status.MATCH : Status.MISMATCH;

        return Optional.of(new AmountComparisonResponse(
                claimReference, status, bill, form, difference));
    }

    private AmountEvidence reviewed(AmountEvidence fallback, Role role) {
        return amounts.latest(fallback.documentId()).map(entry -> entry.role() == role
                ? new AmountEvidence(fallback.documentId(), entry.pageNumber(), entry.amountInr(), "REVIEWER")
                : new AmountEvidence(fallback.documentId(), null, null)).orElse(fallback);
    }

    private Optional<List<PageText>> readPages(
            String claimReference, long documentId) throws Exception {
        try {
            return extractionService.extract(claimReference, documentId);
        } catch (ClaimDocumentExtractionService.UnreadablePdfException error) {
            // The document belongs to the claim, but its contents need manual review.
            return Optional.of(List.of());
        }
    }
}