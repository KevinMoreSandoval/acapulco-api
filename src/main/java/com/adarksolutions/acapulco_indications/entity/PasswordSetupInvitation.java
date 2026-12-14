package com.adarksolutions.acapulco_indications.entity;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "password_setup_invitations")
@Getter
@Setter
public class PasswordSetupInvitation {
    @Id private UUID userId;
    @Column(nullable = false, unique = true, length = 64) private String tokenHash;
    @Column(nullable = false, length = 64) private String credentialFingerprint;
    @Column(nullable = false, length = 150) private String email;
    @Column(nullable = false) private Instant expiresAt;
    @Column(nullable = false) private Instant sentAt;
    private Instant consumedAt;
}
