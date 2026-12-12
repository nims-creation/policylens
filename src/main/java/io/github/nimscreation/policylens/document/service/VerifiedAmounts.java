package io.github.nimscreation.policylens.document.service;

import io.github.nimscreation.policylens.claim.enums.ReviewStatus;
import io.github.nimscreation.policylens.claim.repository.ClaimReviewRepository;
import io.github.nimscreation.policylens.document.extraction.BillImage;
import java.math.BigDecimal;
import java.util.Optional;
import org.apache.pdfbox.Loader;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VerifiedAmounts {
    public enum Role { BILL, FORM }
    public record Entry(Role role, int pageNumber, BigDecimal amountInr, String billNumber, String reviewerId) {}

    private final JdbcTemplate jdbc;
    private final ClaimReviewRepository claims;
    private final ClaimDocumentContentService documents;

    public VerifiedAmounts(JdbcTemplate jdbc, ClaimReviewRepository claims, ClaimDocumentContentService documents) {
        this.jdbc = jdbc;
        this.claims = claims;
        this.documents = documents;
    }

    public Optional<Entry> latest(long id) {
        return jdbc.query("""
                SELECT document_role, page_number, amount_inr, bill_number, reviewer_id
                FROM verified_document_amounts WHERE document_id = ? ORDER BY id DESC LIMIT 1
                """, (rs, row) -> new Entry(Role.valueOf(rs.getString(1)), rs.getInt(2),
                rs.getBigDecimal(3), rs.getString(4), rs.getString(5)), id).stream().findFirst();
    }

    public static boolean valid(BigDecimal value) {
        return value != null && value.signum() > 0 && value.compareTo(new BigDecimal("9999999999.99")) <= 0
                && value.stripTrailingZeros().scale() <= 2;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(String reference, long id, Entry entry) throws Exception {
        if (entry.role() == null || !valid(entry.amountInr()) || entry.pageNumber() < 1
                || entry.reviewerId() == null || entry.reviewerId().isBlank() || entry.reviewerId().length() > 128
                || (entry.billNumber() != null && entry.billNumber().length() > 128)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Check amount, role, page and reviewer");
        }
        var source = documents.findContent(reference, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int pages = 1;
        try (var stream = source.openStream().call()) {
            var image = BillImage.mime(source.originalFilename());
            if (image == null) {
                try (var pdf = Loader.loadPDF(stream.readAllBytes())) {
                    pages = pdf.getNumberOfPages();
                }
            } else {
                BillImage.validate(stream.readAllBytes(), image);
            }
        } catch (java.io.IOException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Unreadable source", ex);
        }
        if (entry.pageNumber() > pages) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var claim = claims.lockClaim(reference).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (claim.status() == ReviewStatus.REVIEWED) throw new ResponseStatusException(HttpStatus.CONFLICT);
        jdbc.update("""
                INSERT INTO verified_document_amounts
                    (document_id, document_role, page_number, amount_inr, bill_number, reviewer_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, entry.role().name(), entry.pageNumber(), entry.amountInr(),
                entry.billNumber(), entry.reviewerId().strip());
    }
}
