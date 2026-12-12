package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.document.extraction.PdfTextExtractor;
import io.github.nimscreation.policylens.policy.dto.PolicyPageResponse;
import io.github.nimscreation.policylens.policy.entity.PolicyVersion;
import io.github.nimscreation.policylens.policy.repository.PolicyVersionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class PolicyPageService {

    private final PolicyVersionRepository policyVersionRepository;
    private final PdfTextExtractor pdfTextExtractor;

    private final JdbcTemplate db;

    public PolicyPageService(PolicyVersionRepository policyVersionRepository, PdfTextExtractor pdfTextExtractor,
            JdbcTemplate db) {
        this.policyVersionRepository = policyVersionRepository;
        this.pdfTextExtractor = pdfTextExtractor;
        this.db = db;
    }

    public Optional<PolicyPageResponse> findPage(long policyVersionId, int pageNumber)
            throws IOException {
        if (policyVersionId < 1 || pageNumber < 1) {
            throw new IllegalArgumentException("Policy version ID and page number must be positive");
        }

        Optional<PolicyVersion> result = policyVersionRepository.findById(policyVersionId);
        if (result.isEmpty()) {
            return Optional.empty();
        }

        PolicyVersion policy = result.get();
        if (Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM policy_sources WHERE policy_id=?)", Boolean.class, policyVersionId))) {
            return db.query("SELECT pages[?] FROM policy_sources WHERE policy_id=? AND cardinality(pages)>=?",
                    (rs, row) -> new PolicyPageResponse(policyVersionId, policy.getVersionReference(),
                            pageNumber, rs.getString(1)), pageNumber, policyVersionId, pageNumber)
                    .stream().findFirst();
        }
        byte[] source = readSource(policy.getDocumentKey());
        String digest;
        try {
            digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
        var pages = pdfTextExtractor.extract(source, PolicyCatalog.sortByPosition(digest));
        if (pageNumber > pages.size()) {
            return Optional.empty();
        }

        var page = pages.get(pageNumber - 1);
        return Optional.of(new PolicyPageResponse(
                policy.getId(),
                policy.getVersionReference(),
                page.pageNumber(),
                page.text()
        ));
    }

    static byte[] readSource(String key) throws IOException {
        Path policyRoot = Path.of("policies").toRealPath();
        Path pdfPath = Path.of(key).toRealPath();

        if (!pdfPath.startsWith(policyRoot) || !Files.isRegularFile(pdfPath)) {
            throw new IOException("Invalid policy document location");
        }

        try (var input = Files.newInputStream(pdfPath)) {
            byte[] pdf = input.readNBytes(10485761);
            if (pdf.length > 10485760) throw new IOException("PDF exceeds 10 MiB");
            return pdf;
        }
    }
}
