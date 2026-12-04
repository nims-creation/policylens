package io.github.nimscreation.policylens.claim.repository;

import io.github.nimscreation.policylens.claim.entity.Claim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    Optional<Claim> findByClaimReference(String claimReference);
}
