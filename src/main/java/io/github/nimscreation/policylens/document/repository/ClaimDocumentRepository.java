package io.github.nimscreation.policylens.document.repository;

import io.github.nimscreation.policylens.document.entity.ClaimDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, Long> {

    List<ClaimDocument> findByClaimIdOrderByUploadedAtDescIdDesc(Long claimId);
}