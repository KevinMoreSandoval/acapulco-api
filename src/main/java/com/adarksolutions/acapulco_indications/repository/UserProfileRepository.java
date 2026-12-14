package com.adarksolutions.acapulco_indications.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.UserProfile;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {}
