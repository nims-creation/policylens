package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.dto.ClaimResponse;
import io.github.nimscreation.policylens.claim.dto.CreateClaimRequest;
import io.github.nimscreation.policylens.claim.entity.Claim;
import io.github.nimscreation.policylens.claim.repository.ClaimRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class ClaimService {

    private final ClaimRepository claimRepository;
    private final JdbcTemplate db;

    public ClaimService(ClaimRepository claimRepository, JdbcTemplate db) {
        this.claimRepository = claimRepository;
        this.db = db;
    }

    @Transactional
    public ClaimResponse createClaim(CreateClaimRequest request) {
        if (request == null || request.policyVersionId() == null) {
            throw new IllegalArgumentException("Policy version ID is required");
        }

        Long policyVersionId = request.policyVersionId();

        if (policyVersionId <= 0) {
            throw new IllegalArgumentException("Policy version ID must be positive");
        }

        if (db.queryForList("SELECT id FROM policy_versions WHERE id=? AND active FOR SHARE",
                Long.class, policyVersionId).isEmpty()) {
            throw new IllegalArgumentException("Unknown or inactive policy version ID: " + policyVersionId);
        }

        String claimReference = "CL-" + UUID.randomUUID();
        Claim claim = new Claim(claimReference, policyVersionId);
        Claim savedClaim = claimRepository.save(claim);

        return toResponse(savedClaim);
    }

    @Transactional(readOnly = true)
    public Optional<ClaimResponse> findByReference(String claimReference) {
        return claimRepository.findByClaimReference(claimReference)
                .map(this::toResponse);
    }

    private ClaimResponse toResponse(Claim claim) {
        return new ClaimResponse(
                claim.getClaimReference(),
                claim.getPolicyVersionId(),
                claim.getReviewStatus(),
                claim.getCreatedAt()
        );
    }
}