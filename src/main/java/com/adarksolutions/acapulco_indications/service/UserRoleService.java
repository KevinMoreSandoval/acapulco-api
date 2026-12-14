package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.response.UserRoleResponse;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.entity.UserRoleId;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;

@Service
@Transactional(readOnly = true)
public class UserRoleService {
    private final UserRoleRepository repository;
    private final UserRepository ownerRepository;
    private final RoleRepository targetRepository;
    private final AuditRecorder audit;

    public UserRoleService(UserRoleRepository repository,
            UserRepository ownerRepository, RoleRepository targetRepository, AuditRecorder audit) {
        this.repository = repository;
        this.ownerRepository = ownerRepository;
        this.targetRepository = targetRepository;
        this.audit = audit;
    }

    public PageResponse<UserRoleResponse> list(UUID ownerId, int page, int size) {
        if (!ownerRepository.existsById(ownerId)) {
            throw new ResourceNotFoundException("User", ownerId);
        }
        return PageResponse.from(repository.findByUser_Id(ownerId,
                PageRequest.of(page, size, Sort.by("role.id"))).map(entity ->
                        new UserRoleResponse(entity.getUser().getId(),
                                entity.getRole().getId())));
    }

    @Transactional
    public void assign(UUID ownerId, UUID targetId) {
        var owner = ownerRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User", ownerId));
        var target = targetRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Role", targetId));
        if (!repository.existsById(key(ownerId, targetId))) {
            var relation = new UserRole();
            relation.setUser(owner);
            relation.setRole(target);
            repository.saveAndFlush(relation);
            audit.record(AuditAction.ASSIGN_ROLE, "user-roles", ownerId + ":" + targetId, null,
                    null, audit.snapshot(new UserRoleResponse(ownerId, targetId)));
        }
    }

    @Transactional
    public void unassign(UUID ownerId, UUID targetId) {
        if (!ownerRepository.existsById(ownerId)) {
            throw new ResourceNotFoundException("User", ownerId);
        }
        var relation = repository.findById(key(ownerId, targetId));
        if (relation.isPresent()) {
            String before = audit.snapshot(new UserRoleResponse(ownerId, targetId));
            repository.delete(relation.get());
            repository.flush();
            audit.record(AuditAction.REVOKE_ROLE, "user-roles", ownerId + ":" + targetId, null, before, null);
        }
    }

    private UserRoleId key(UUID ownerId, UUID targetId) {
        var key = new UserRoleId();
        key.setUser(ownerId);
        key.setRole(targetId);
        return key;
    }
}
