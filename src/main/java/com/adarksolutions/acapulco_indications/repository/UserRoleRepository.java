package com.adarksolutions.acapulco_indications.repository;

import java.util.UUID;
import java.util.List;
import java.util.Collection;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.entity.UserRoleId;

public interface UserRoleRepository extends JpaRepository<UserRole, UserRoleId> {
    @EntityGraph(attributePaths = "role")
    List<UserRole> findByUser_IdIn(Collection<UUID> userIds);
    boolean existsByUser_Id(UUID userId);
    List<UserRole> findByRole_Id(UUID roleId);
    Page<UserRole> findByUser_Id(UUID ownerId, Pageable pageable);
}
