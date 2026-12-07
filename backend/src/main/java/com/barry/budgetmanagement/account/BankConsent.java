package com.barry.budgetmanagement.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

/**
 * Consent given to a data provider to read the accounts of one bank (Enable Banking session).
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "bank_consent")
public class BankConsent {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BankProvider provider;

    @Column(name = "bank_name", nullable = false)
    private String bankName;

    @Column(name = "bank_country", nullable = false, length = 2)
    private String bankCountry;

    @Column(name = "external_session_id", nullable = false)
    private String externalSessionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConsentStatus status;

    @Column(name = "valid_until", nullable = false)
    private Instant validUntil;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Optimistic locking: a concurrent update fails instead of silently overwriting.
     */
    @Version
    private long version;

    @Builder
    private BankConsent(@NonNull BankProvider provider, @NonNull String bankName, @NonNull String bankCountry,
                        @NonNull String externalSessionId, @NonNull Instant validUntil) {
        this.provider = provider;
        this.bankName = bankName;
        this.bankCountry = bankCountry;
        this.externalSessionId = externalSessionId;
        this.validUntil = validUntil;
        this.status = ConsentStatus.ACTIVE;
    }

    public void markExpired() {
        this.status = ConsentStatus.EXPIRED;
    }

    public void markRevoked() {
        this.status = ConsentStatus.REVOKED;
    }
}
