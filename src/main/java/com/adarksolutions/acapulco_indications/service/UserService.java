package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.adarksolutions.acapulco_indications.dto.request.UserRequest;
import com.adarksolutions.acapulco_indications.dto.response.UserResponse;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.UserProfileRepository;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;
import com.adarksolutions.acapulco_indications.exception.ResourceConflictException;

@Service
@Transactional(readOnly = true)
public class UserService extends CrudService<User, UUID, UserRequest, UserResponse> {
    private final PasswordEncoder passwordEncoder;
    private final UserProfileRepository profiles;
    private final UserRoleRepository roles;

    public UserService(UserRepository repository, PasswordEncoder passwordEncoder,
            UserProfileRepository profiles, UserRoleRepository roles, AuditRecorder audit) {
        super(repository, "users", audit);
        this.passwordEncoder = passwordEncoder;
        this.profiles = profiles;
        this.roles = roles;
    }

    @Override
    protected User newEntity() {
        return new User();
    }

    @Transactional
    public void updateAccount(UUID id, String email, boolean active, String password) {
        User user = require(id);
        String before = audit.snapshot(toResponse(user));
        user.setEmail(email.trim().toLowerCase(java.util.Locale.ROOT));
        user.setActive(active);
        if (password != null) user.setPasswordHash(passwordEncoder.encode(password));
        repository.saveAndFlush(user);
        audit.record(com.adarksolutions.acapulco_indications.audit.AuditAction.UPDATE,
                "users", id, null, before, audit.snapshot(toResponse(user)));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        User user = require(id);
        if (profiles.existsById(id) || roles.existsByUser_Id(id)) {
            throw new ResourceConflictException("Retira el perfil y los roles antes de eliminar el usuario.");
        }
        String before = audit.snapshot(toResponse(user));
        repository.delete(user);
        repository.flush();
        audit.record(com.adarksolutions.acapulco_indications.audit.AuditAction.DELETE,
                "users", id, null, before, null);
    }

    @Override
    protected void apply(UserRequest request, User entity) {
        entity.setEmail(request.email().trim().toLowerCase(java.util.Locale.ROOT));
        entity.setPasswordHash(passwordEncoder.encode(request.password()));
        entity.setActive(request.active());
    }

    @Override
    protected UserResponse toResponse(User entity) {
        return new UserResponse(entity.getId(), entity.getEmail(), entity.isActive(), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
