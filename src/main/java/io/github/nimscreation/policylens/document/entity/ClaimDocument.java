package io.github.nimscreation.policylens.document.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "claim_documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClaimDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "claim_id", nullable = false)
    private Long claimId;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "storage_key", nullable = false, unique = true, length = 1024)
    private String storageKey;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    public ClaimDocument(Long claimId, String originalFilename, String storageKey,
                         String contentType, long fileSizeBytes) {
        if (claimId == null || claimId <= 0) {
            throw new IllegalArgumentException("Claim ID must be positive");
        }
        if (fileSizeBytes <= 0) {
            throw new IllegalArgumentException("File must contain at least one byte");
        }

        this.claimId = claimId;
        this.originalFilename = requireText(originalFilename, "Original filename");
        this.storageKey = requireText(storageKey, "Storage key");
        this.contentType = requireText(contentType, "Content type");
        this.fileSizeBytes = fileSizeBytes;
        this.uploadedAt = Instant.now();
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.strip();
    }
}