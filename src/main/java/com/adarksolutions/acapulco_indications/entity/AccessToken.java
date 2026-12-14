package com.adarksolutions.acapulco_indications.entity;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "access_tokens", indexes = @Index(name = "idx_access_tokens_expiry", columnList = "expires_at"))
@Getter
@Setter
public class AccessToken {
    @Id
    @Column(length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 64)
    private String credentialFingerprint;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
