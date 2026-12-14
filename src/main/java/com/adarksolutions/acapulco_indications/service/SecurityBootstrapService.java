package com.adarksolutions.acapulco_indications.service;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import com.adarksolutions.acapulco_indications.dto.response.SecurityPolicyResponse;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.entity.Role;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;
import com.adarksolutions.acapulco_indications.security.Permission;

@Service
public class SecurityBootstrapService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserRoleRepository assignments;
    private final PasswordEncoder encoder;
    private final AuditRecorder audit;

    public SecurityBootstrapService(UserRepository users, RoleRepository roles,
            UserRoleRepository assignments, PasswordEncoder encoder, AuditRecorder audit) {
        this.users = users;
        this.roles = roles;
        this.assignments = assignments;
        this.encoder = encoder;
        this.audit = audit;
    }

    @Transactional
    public void initialize(String email, String password) {
        migrateLegacyRoles();
        // Las cuentas y permisos existentes nunca se restablecen al reiniciar.
        if (users.count() != 0) {
            return;
        }
        if (email == null || !email.contains("@") || password == null || password.length() < 12) {
            throw new IllegalStateException("Configura ADMIN_EMAIL y ADMIN_PASSWORD (mínimo 12 caracteres).");
        }
        Role admin = createRole("SUPER_ADMIN", "Administración de cuentas, roles y catálogo",
                EnumSet.allOf(Permission.class));
        createRole("ADMIN", "Personal del laboratorio: gestión del catálogo", catalogPermissions());

        var user = new User();
        user.setEmail(email.trim().toLowerCase(Locale.ROOT));
        user.setPasswordHash(encoder.encode(password));
        user.setActive(true);
        users.saveAndFlush(user);

        var assignment = new UserRole();
        assignment.setUser(user);
        assignment.setRole(admin);
        assignments.saveAndFlush(assignment);
        audit.record(AuditAction.INITIALIZE_SECURITY, "security-policy", "initialization",
                null, null, policySnapshot());
    }

    private Set<Permission> catalogPermissions() {
        return EnumSet.of(Permission.CATALOG_READ_DRAFTS, Permission.CATALOG_CREATE,
                Permission.CATALOG_UPDATE, Permission.CATALOG_DELETE, Permission.CATALOG_PUBLISH);
    }

    @Transactional
    public void initializeLaboratoryAdmin(String email, String password) {
        if ((email == null || email.isBlank()) && (password == null || password.isBlank())) {
            return;
        }
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.length() > 150 || !normalizedEmail.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new IllegalStateException("Configura LAB_ADMIN_EMAIL con un correo válido.");
        }
        var existing = users.findByEmailIgnoreCase(normalizedEmail);
        if (existing.isPresent()) {
            boolean alreadyAdmin = assignments.findByUser_IdIn(java.util.List.of(existing.get().getId()))
                    .stream().anyMatch(assignment -> assignment.getRole().getName().equals("ADMIN"));
            if (!alreadyAdmin) {
                throw new IllegalStateException("LAB_ADMIN_EMAIL pertenece a una cuenta existente sin rol ADMIN; no se modificó esa cuenta.");
            }
            // Never reset passwords, account status, role assignments or role permissions on restart.
            return;
        }
        if (password == null || password.length() < 12
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Configura LAB_ADMIN_PASSWORD (mínimo 12 caracteres y máximo 72 bytes UTF-8).");
        }
        Role admin = roles.findByName("ADMIN").orElseGet(() ->
                createRole("ADMIN", "Personal del laboratorio: gestión del catálogo", catalogPermissions()));
        var user = new User();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(encoder.encode(password));
        user.setActive(true);
        users.saveAndFlush(user);

        var assignment = new UserRole();
        assignment.setUser(user);
        assignment.setRole(admin);
        assignments.saveAndFlush(assignment);
        audit.record(AuditAction.INITIALIZE_SECURITY, "security-policy", "laboratory-admin-initialization",
                null, null, policySnapshot());
    }

    private void migrateLegacyRoles() {
        if (roles.findByName("SUPER_ADMIN").isPresent()) {
            return;
        }
        var legacy = roles.findByName("ADMIN").filter(role ->
                role.getPermissions().contains(Permission.ROLES_PERMISSIONS_MANAGE)
                        && role.getPermissions().contains(Permission.USER_ROLES_MANAGE));
        if (legacy.isEmpty()) {
            return;
        }
        String before = policySnapshot();
        // Conserva los UUID y las asignaciones del administrador de la versión anterior.
        Role ownerRole = legacy.get();
        ownerRole.setName("SUPER_ADMIN");
        ownerRole.setPermissions(new java.util.HashSet<>(EnumSet.allOf(Permission.class)));
        roles.saveAndFlush(ownerRole);

        Role staffRole = roles.findByName("EDITOR").orElseGet(Role::new);
        staffRole.setName("ADMIN");
        staffRole.setDescription("Personal del laboratorio: gestión del catálogo");
        staffRole.setPermissions(new java.util.HashSet<>(catalogPermissions()));
        roles.saveAndFlush(staffRole);

        roles.findByName("VIEWER").filter(role -> role.getPermissions().isEmpty()).ifPresent(role -> {
            assignments.deleteAll(assignments.findByRole_Id(role.getId()));
            assignments.flush();
            roles.delete(role);
            roles.flush();
        });
        audit.record(AuditAction.MIGRATE_ROLES, "security-policy", "legacy-role-conversion",
                null, before, policySnapshot());
    }

    private String policySnapshot() {
        var permissions = new java.util.TreeMap<String, Set<Permission>>();
        var members = new java.util.TreeMap<String, Set<java.util.UUID>>();
        roles.findAll().forEach(role -> {
            permissions.put(role.getName(), Set.copyOf(role.getPermissions()));
            members.put(role.getName(), assignments.findByRole_Id(role.getId()).stream()
                    .map(assignment -> assignment.getUser().getId())
                    .collect(java.util.stream.Collectors.toSet()));
        });
        return audit.snapshot(new SecurityPolicyResponse(permissions, members));
    }

    private Role createRole(String name, String description, Set<Permission> permissions) {
        Role role = roles.findByName(name).orElseGet(Role::new);
        role.setName(name);
        role.setDescription(description);
        role.setPermissions(new java.util.HashSet<>(permissions));
        return roles.saveAndFlush(role);
    }
}
