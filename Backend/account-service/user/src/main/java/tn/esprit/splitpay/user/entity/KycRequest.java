package tn.esprit.splitpay.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A KYC submission. The document number is sensitive: it is never logged,
 * never returned in list endpoints and only exposed to its owner and to ADMINs.
 */
@Entity
@Table(name = "kyc_requests")
@Getter
@Setter
@NoArgsConstructor
public class KycRequest {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** Reference to users.id, kept as an id only (no JPA association). */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 30)
    private DocumentType documentType;

    /** Sensitive: never logged, never included in list responses. */
    @Column(name = "document_number", nullable = false, length = 100)
    private String documentNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private KycRequestStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    /** ADMIN user id that reviewed the request. */
    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
