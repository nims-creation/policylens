package io.github.nimscreation.policylens.document.repository;

import io.github.nimscreation.policylens.document.entity.ClaimDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, Long> {

    List<ClaimDocument> findByClaimIdOrderByUploadedAtDescIdDesc(Long claimId);

    Optional<ClaimDocument> findByIdAndClaimId(Long id, Long claimId);
}