package io.github.nimscreation.policylens.document.service;

import io.github.nimscreation.policylens.claim.repository.ClaimRepository;
import io.github.nimscreation.policylens.document.dto.ClaimDocumentResponse;
import io.github.nimscreation.policylens.document.entity.ClaimDocument;
import io.github.nimscreation.policylens.document.repository.ClaimDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ClaimDocumentService {

    private final ClaimRepository claimRepository;
    private final ClaimDocumentRepository documentRepository;

    @Transactional(readOnly = true)
    public Optional<List<ClaimDocumentResponse>> listByClaimReference(String claimReference) {
        return claimRepository.findByClaimReference(claimReference)
                .map(claim -> documentRepository
                        .findByClaimIdOrderByUploadedAtDescIdDesc(claim.getId())
                        .stream()
                        .map(this::toResponse)
                        .toList());
    }

    private ClaimDocumentResponse toResponse(ClaimDocument document) {
        return new ClaimDocumentResponse(
                document.getId(),
                document.getOriginalFilename(),
                document.getContentType(),
                document.getFileSizeBytes(),
                document.getUploadedAt()
        );
    }
}