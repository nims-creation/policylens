package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.dto.ClaimResponse;
import io.github.nimscreation.policylens.claim.repository.ClaimRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ClaimService {

    private final ClaimRepository claimRepository;

    @Transactional(readOnly = true)
    public Optional<ClaimResponse> findByReference(String claimReference) {
        return claimRepository.findByClaimReference(claimReference)
                .map(claim -> new ClaimResponse(
                        claim.getClaimReference(),
                        claim.getPolicyVersionId(),
                        claim.getReviewStatus(),
                        claim.getCreatedAt()
                ));
    }
}
