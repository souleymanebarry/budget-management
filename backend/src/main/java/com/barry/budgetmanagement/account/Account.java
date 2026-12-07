package com.barry.budgetmanagement.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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
 * Bank account. Identified by {@code externalAccountKey}, which is stable across consents
 * (Enable Banking identification_hash). {@code externalAccountId} only lives as long as the
 * current consent and must never be used as a key.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "account")
public class Account {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BankProvider provider;

    @Column(name = "external_account_key", nullable = false)
    private String externalAccountKey;

    @Column(name = "external_account_id")
    private String externalAccountId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consent_id")
    private BankConsent consent;

    @Column(name = "display_name")
    private String displayName;

    @Column(name = "masked_iban")
    private String maskedIban;

    @Column(nullable = false, length = 3)
    private String currency;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Optimistic locking: a concurrent update fails instead of silently overwriting.
     */
    @Version
    private long version;

    @Builder
    private Account(@NonNull BankProvider provider, @NonNull String externalAccountKey, @NonNull String currency) {
        this.provider = provider;
        this.externalAccountKey = externalAccountKey;
        this.currency = currency;
    }

    /**
     * Links the account to a new consent, whose account id replaces the previous one.
     *
     * @param consent           the new consent
     * @param externalAccountId account id within the new consent
     */
    public void attachConsent(BankConsent consent, String externalAccountId) {
        this.consent = consent;
        this.externalAccountId = externalAccountId;
    }

    public void describe(String displayName, String maskedIban) {
        this.displayName = displayName;
        this.maskedIban = maskedIban;
    }
}
