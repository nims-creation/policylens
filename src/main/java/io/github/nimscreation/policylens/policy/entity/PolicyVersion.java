package io.github.nimscreation.policylens.policy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "policy_versions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_policy_versions_edition",
                columnNames = {"insurer_name", "product_name", "version_reference"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "insurer_name", nullable = false)
    private String insurerName;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "version_reference", nullable = false)
    private String versionReference;

    @Column(name = "document_key", nullable = false, length = 1024)
    private String documentKey;

    public PolicyVersion(String insurerName, String productName,
                         String versionReference, String documentKey) {
        this.insurerName = requireText(insurerName, "Insurer name");
        this.productName = requireText(productName, "Product name");
        this.versionReference = requireText(versionReference, "Version reference");
        this.documentKey = requireText(documentKey, "Document key");
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.strip();
    }
}
