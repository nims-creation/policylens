package io.github.nimscreation.policylens.document.service;

import io.github.nimscreation.policylens.claim.entity.Claim;
import io.github.nimscreation.policylens.claim.repository.ClaimRepository;
import io.github.nimscreation.policylens.document.dto.ClaimDocumentResponse;
import io.github.nimscreation.policylens.document.entity.ClaimDocument;
import io.github.nimscreation.policylens.document.repository.ClaimDocumentRepository;
import io.github.nimscreation.policylens.document.storage.LocalDocumentStorage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ClaimDocumentService {

    private static final Logger log = LoggerFactory.getLogger(ClaimDocumentService.class);

    private final ClaimRepository claimRepository;
    private final ClaimDocumentRepository documentRepository;
    private final LocalDocumentStorage documentStorage;

    @Transactional
    public Optional<ClaimDocumentResponse> upload(
            String claimReference,
            String originalFilename,
            String contentType,
            InputStream source) {

        Optional<Claim> claim = claimRepository.findByClaimReference(claimReference);
        if (claim.isEmpty()) {
            return Optional.empty();
        }

        if (originalFilename == null || originalFilename.isBlank()
                || originalFilename.length() > 255) {
            throw new IllegalArgumentException("Filename must contain 1 to 255 characters");
        }

        String mediaType = contentType == null || contentType.isBlank()
                ? "application/octet-stream"
                : contentType.strip();

        if (mediaType.length() > 255) {
            throw new IllegalArgumentException("Content type exceeds 255 characters");
        }

        LocalDocumentStorage.StoredFile stored;
        try {
            stored = documentStorage.store(source);
        } catch (IOException error) {
            throw new UncheckedIOException("Could not store the claim document", error);
        }

        registerRollbackCleanup(stored.storageKey());

        ClaimDocument document = new ClaimDocument(
                claim.get().getId(),
                originalFilename,
                stored.storageKey(),
                mediaType,
                stored.fileSizeBytes()
        );

        return Optional.of(toResponse(documentRepository.save(document)));
    }

    @Transactional(readOnly = true)
    public Optional<List<ClaimDocumentResponse>> listByClaimReference(String claimReference) {
        return claimRepository.findByClaimReference(claimReference)
                .map(claim -> documentRepository
                        .findByClaimIdOrderByUploadedAtDescIdDesc(claim.getId())
                        .stream()
                        .map(this::toResponse)
                        .toList());
    }

    private void registerRollbackCleanup(String storageKey) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            try {
                                documentStorage.delete(storageKey);
                            } catch (IOException error) {
                                log.error("Could not clean up rolled-back document {}",
                                        storageKey, error);
                            }
                        } else if (status == STATUS_UNKNOWN) {
                            log.warn("Transaction outcome unknown for stored document {}",
                                    storageKey);
                        }
                    }
                });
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