package com.adarksolutions.acapulco_indications.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.PasswordSetupInvitation;

public interface PasswordSetupInvitationRepository extends JpaRepository<PasswordSetupInvitation, UUID> {
    Optional<PasswordSetupInvitation> findByTokenHash(String tokenHash);
}
