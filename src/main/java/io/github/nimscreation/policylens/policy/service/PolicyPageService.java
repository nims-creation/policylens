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
        if (policy.getDocumentKey().startsWith("sha256:")) {
            return db.query("SELECT pages[?] FROM policy_sources WHERE policy_id=? AND cardinality(pages)>=?",
                    (rs, row) -> new PolicyPageResponse(policyVersionId, policy.getVersionReference(),
                            pageNumber, rs.getString(1)), pageNumber, policyVersionId, pageNumber)
                    .stream().findFirst();
        }
        Path policyRoot = Path.of("policies").toRealPath();
        Path pdfPath = Path.of(policy.getDocumentKey()).toRealPath();

        if (!pdfPath.startsWith(policyRoot) || !Files.isRegularFile(pdfPath)) {
            throw new IOException("Invalid policy document location");
        }

        var pages = pdfTextExtractor.extract(Files.readAllBytes(pdfPath));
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
}