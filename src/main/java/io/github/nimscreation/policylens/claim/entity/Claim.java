package io.github.nimscreation.policylens.claim.entity;

import io.github.nimscreation.policylens.claim.enums.ReviewStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "claims")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "claim_reference", nullable = false, unique = true)
    private String claimReference;

    @Column(name = "policy_version_id", nullable = false)
    private Long policyVersionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false)
    private ReviewStatus reviewStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Claim(String claimReference, Long policyVersionId) {
        if (claimReference == null || claimReference.isBlank()) {
            throw new IllegalArgumentException("Claim reference is required");
        }

        this.claimReference = claimReference.strip();
        this.policyVersionId = Objects.requireNonNull(policyVersionId, "Policy version ID is required");
        this.reviewStatus = ReviewStatus.NEW;
        this.createdAt = Instant.now();
    }
}
