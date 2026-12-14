package com.adarksolutions.acapulco_indications.service;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.context.SecurityContextHolder;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.*;
import com.adarksolutions.acapulco_indications.dto.response.ManagedUserResponse;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.repository.*;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.exception.ResourceConflictException;

@Service
@Transactional(readOnly = true)
public class ManagedUserService {
    private final java.security.SecureRandom random = new java.security.SecureRandom();
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserRoleRepository assignments;
    private final UserProfileRepository profiles;
    private final UserService accounts;
    private final UserProfileService profileService;
    private final UserRoleService roleService;
    private final PasswordSetupService passwordSetup;

    public ManagedUserService(UserRepository users, RoleRepository roles, UserRoleRepository assignments,
            UserProfileRepository profiles, UserService accounts, UserProfileService profileService, UserRoleService roleService,
            PasswordSetupService passwordSetup) {
        this.users = users; this.roles = roles; this.assignments = assignments; this.profiles = profiles;
        this.accounts = accounts; this.profileService = profileService; this.roleService = roleService;
        this.passwordSetup = passwordSetup;
    }

    public PageResponse<ManagedUserResponse> list(String search, Boolean active, UUID roleId, int page, int size) {
        String pattern = "%" + search.trim().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var result = users.findForManagement(pattern, active, roleId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))));
        var byUser = assignments.findByUser_IdIn(result.getContent().stream().map(User::getId).toList())
                .stream().collect(Collectors.groupingBy(row -> row.getUser().getId()));
        var pending = passwordSetup.pendingUsers(result.getContent());
        return PageResponse.from(result.map(user -> response(user, byUser.getOrDefault(user.getId(), List.of()), pending.contains(user.getId()))));
    }

    @Transactional
    public ManagedUserResponse create(ManagedUserRequest request) {
        validatePassword(request.password());
        validateRoles(request);
        // New accounts are active. Without an explicit password, create an unshared,
        // unpredictable credential until a separate activation flow sets one.
        String password = request.password();
        if (password == null) {
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        }
        var account = accounts.create(new UserRequest(request.email(), password, true));
        profileService.create(account.id(), profileRequest(request));
        request.roleIds().forEach(role -> roleService.assign(account.id(), role));
        if (request.password() == null) passwordSetup.invite(account.id(), request.firstName());
        return get(account.id());
    }

    @Transactional
    public ManagedUserResponse update(UUID id, ManagedUserRequest request) {
        validatePassword(request.password());
        var user = require(id);
        validateRoles(request);
        boolean active = request.active() == null ? user.isActive() : request.active();
        if (isSelf(user) && (!active || roles.findAllById(request.roleIds()).stream().noneMatch(role -> role.getName().equals("SUPER_ADMIN")))) {
            throw new ResourceConflictException("No puedes desactivar tu cuenta ni retirar tu propio rol de superadmin.");
        }
        accounts.updateAccount(id, request.email(), active, request.password());
        if (profiles.existsById(id)) {
            var current = profileService.get(id);
            profileService.update(id, new UserProfileRequest(request.firstName(), request.lastName(), current.documentType(),
                    current.documentNumber(), current.phoneNumber(), current.birthDate(), current.profileImageUrl()));
        } else profileService.create(id, profileRequest(request));
        var currentRoles = assignments.findByUser_IdIn(List.of(id)).stream().map(row -> row.getRole().getId()).toList();
        currentRoles.stream().filter(role -> !request.roleIds().contains(role)).forEach(role -> roleService.unassign(id, role));
        request.roleIds().stream().filter(role -> !currentRoles.contains(role)).forEach(role -> roleService.assign(id, role));
        return get(id);
    }

    @Transactional
    public void delete(UUID id) {
        var user = require(id);
        if (isSelf(user)) throw new ResourceConflictException("No puedes eliminar tu propia cuenta.");
        assignments.findByUser_IdIn(List.of(id)).stream().map(row -> row.getRole().getId()).toList()
                .forEach(role -> roleService.unassign(id, role));
        if (profiles.existsById(id)) profileService.delete(id);
        accounts.delete(id);
    }

    private ManagedUserResponse get(UUID id) {
        var user = require(id);
        return response(user, assignments.findByUser_IdIn(List.of(id)), passwordSetup.pendingUsers(List.of(user)).contains(id));
    }
    private User require(UUID id) { return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("Usuario", id)); }
    private boolean isSelf(User user) { return user.getEmail().equalsIgnoreCase(SecurityContextHolder.getContext().getAuthentication().getName()); }
    private void validateRoles(ManagedUserRequest request) {
        if (roles.findAllById(request.roleIds()).size() != request.roleIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uno o más roles no están disponibles.");
        }
    }
    private void validatePassword(String password) {
        // Avoid exposing rejected password values through Bean Validation logging.
        if (password != null && (password.isBlank() || password.length() < 12 || password.length() > 128)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña admite entre 12 y 128 caracteres.");
        }
    }
    private UserProfileRequest profileRequest(ManagedUserRequest request) {
        return new UserProfileRequest(request.firstName(), request.lastName(), null, null, null, null, null);
    }
    private ManagedUserResponse response(User user, List<UserRole> assigned, boolean invitationPending) {
        var profile = user.getProfile();
        // A profile created in this transaction may not yet be reflected on the inverse relation.
        if (profile == null) profile = profiles.findById(user.getId()).orElse(null);
        return new ManagedUserResponse(user.getId(), profile == null ? null : profile.getFirstName(),
                profile == null ? null : profile.getLastName(), user.getEmail(), user.isActive(), user.getCreatedAt(),
                assigned.stream().map(row -> new ManagedUserResponse.AssignedRole(row.getRole().getId(), row.getRole().getName()))
                        .sorted(Comparator.comparing(ManagedUserResponse.AssignedRole::name)).toList(), invitationPending);
    }
}
