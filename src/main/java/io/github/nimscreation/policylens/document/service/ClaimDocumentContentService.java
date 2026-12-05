package io.github.nimscreation.policylens.document.service;

import io.github.nimscreation.policylens.claim.repository.ClaimRepository;
import io.github.nimscreation.policylens.document.repository.ClaimDocumentRepository;
import io.github.nimscreation.policylens.document.storage.LocalDocumentStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.Optional;
import java.util.concurrent.Callable;

@Service
@RequiredArgsConstructor
public class ClaimDocumentContentService {

    private final ClaimRepository claimRepository;
    private final ClaimDocumentRepository documentRepository;
    private final LocalDocumentStorage documentStorage;

    @Transactional(readOnly = true)
    public Optional<DocumentContent> findContent(String claimReference, Long documentId) {
        return claimRepository.findByClaimReference(claimReference)
                .flatMap(claim ->
                        documentRepository.findByIdAndClaimId(documentId, claim.getId()))
                .map(document -> {
                    String storageKey = document.getStorageKey();

                    return new DocumentContent(
                            document.getOriginalFilename(),
                            document.getFileSizeBytes(),
                            () -> documentStorage.open(storageKey)
                    );
                });
    }

    public record DocumentContent(
            String originalFilename,
            long fileSizeBytes,
            Callable<InputStream> openStream
    ) {
    }
}