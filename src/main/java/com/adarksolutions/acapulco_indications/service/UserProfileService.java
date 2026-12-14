package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.dto.request.UserProfileRequest;
import com.adarksolutions.acapulco_indications.dto.response.UserProfileResponse;
import com.adarksolutions.acapulco_indications.entity.UserProfile;
import com.adarksolutions.acapulco_indications.exception.ResourceConflictException;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.UserProfileRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class UserProfileService {
    private final UserProfileRepository repository;
    private final UserRepository userRepository;
    private final AuditRecorder audit;

    public UserProfileService(UserProfileRepository repository, UserRepository userRepository, AuditRecorder audit) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.audit = audit;
    }

    public UserProfileResponse get(UUID userId) {
        return toResponse(require(userId));
    }

    @Transactional
    public UserProfileResponse create(UUID userId, UserProfileRequest request) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario", userId));
        if (repository.existsById(userId)) {
            throw new ResourceConflictException("El usuario ya tiene un perfil.");
        }
        var profile = new UserProfile();
        profile.setUser(user);
        apply(request, profile);
        var saved = repository.saveAndFlush(profile);
        user.setProfile(saved);
        var response = toResponse(saved);
        audit.record(AuditAction.CREATE, "user-profiles", userId, null, null, audit.snapshot(response));
        return response;
    }

    @Transactional
    public UserProfileResponse update(UUID userId, UserProfileRequest request) {
        var profile = require(userId);
        String before = audit.snapshot(toResponse(profile));
        apply(request, profile);
        var response = toResponse(repository.saveAndFlush(profile));
        audit.record(AuditAction.UPDATE, "user-profiles", userId, null, before, audit.snapshot(response));
        return response;
    }

    @Transactional
    public void delete(UUID userId) {
        var profile = require(userId);
        String before = audit.snapshot(toResponse(profile));
        profile.getUser().setProfile(null);
        repository.delete(profile);
        repository.flush();
        audit.record(AuditAction.DELETE, "user-profiles", userId, null, before, null);
    }

    private UserProfile require(UUID userId) {
        return repository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Perfil", userId));
    }

    private void apply(UserProfileRequest request, UserProfile profile) {
        profile.setFirstName(request.firstName().trim());
        profile.setLastName(request.lastName().trim());
        profile.setDocumentType(request.documentType());
        profile.setDocumentNumber(request.documentNumber());
        profile.setPhoneNumber(request.phoneNumber());
        profile.setBirthDate(request.birthDate());
        profile.setProfileImageUrl(request.profileImageUrl());
    }

    private UserProfileResponse toResponse(UserProfile profile) {
        return new UserProfileResponse(profile.getUserId(), profile.getFirstName(), profile.getLastName(),
                profile.getDocumentType(), profile.getDocumentNumber(), profile.getPhoneNumber(),
                profile.getBirthDate(), profile.getProfileImageUrl(),
                profile.getCreatedAt(), profile.getUpdatedAt());
    }
}
