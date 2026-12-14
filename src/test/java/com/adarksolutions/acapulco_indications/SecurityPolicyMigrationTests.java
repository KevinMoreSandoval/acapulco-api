package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.entity.Role;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.entity.UserRole;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;
import com.adarksolutions.acapulco_indications.security.Permission;
import com.adarksolutions.acapulco_indications.service.SecurityBootstrapService;
import jakarta.persistence.EntityManager;

@SpringBootTest(properties = "app.bootstrap.enabled=false")
@Transactional
class SecurityPolicyMigrationTests {
    @Autowired
    RoleRepository roles;
    @Autowired
    UserRepository users;
    @Autowired
    UserRoleRepository assignments;
    @Autowired
    SecurityBootstrapService bootstrap;
    @Autowired
    EntityManager entityManager;

    @Test
    void upgradesLegacyRolesWithoutChangingAccountIdsOrPasswordsAndRunsOnlyOnce() {
        Role legacyAdmin = role("ADMIN", EnumSet.allOf(Permission.class));
        Role editor = role("EDITOR", EnumSet.of(Permission.CATALOG_CREATE,
                Permission.CATALOG_UPDATE, Permission.CATALOG_DELETE));
        Role viewer = role("VIEWER", Set.of());
        User owner = account("owner@example.com", legacyAdmin);
        User staff = account("staff@example.com", editor);
        User patient = account("patient@example.com", viewer);

        bootstrap.initialize("ignored@example.com", "ignored-password-123");
        entityManager.flush();
        entityManager.clear();

        Role superAdmin = roles.findByName("SUPER_ADMIN").orElseThrow();
        Role admin = roles.findByName("ADMIN").orElseThrow();
        assertThat(superAdmin.getId()).isEqualTo(legacyAdmin.getId());
        assertThat(admin.getId()).isEqualTo(editor.getId());
        assertThat(superAdmin.getPermissions()).containsExactlyInAnyOrderElementsOf(EnumSet.allOf(Permission.class));
        assertThat(admin.getPermissions()).containsExactlyInAnyOrder(Permission.CATALOG_CREATE,
                Permission.CATALOG_UPDATE, Permission.CATALOG_DELETE, Permission.CATALOG_PUBLISH,
                Permission.CATALOG_READ_DRAFTS);
        assertThat(roles.findByName("EDITOR")).isEmpty();
        assertThat(roles.findByName("VIEWER")).isEmpty();
        assertThat(users.findById(owner.getId()).orElseThrow().getRoles())
                .extracting(assignment -> assignment.getRole().getName()).containsExactly("SUPER_ADMIN");
        assertThat(users.findById(staff.getId()).orElseThrow().getRoles())
                .extracting(assignment -> assignment.getRole().getName()).containsExactly("ADMIN");
        assertThat(users.findById(patient.getId()).orElseThrow().getRoles()).isEmpty();
        assertThat(users.findById(owner.getId()).orElseThrow().getPasswordHash()).isEqualTo("existing-hash");

        admin.getPermissions().remove(Permission.CATALOG_DELETE);
        roles.saveAndFlush(admin);
        bootstrap.initialize("ignored@example.com", "ignored-password-123");
        assertThat(roles.findByName("ADMIN").orElseThrow().getPermissions()).doesNotContain(Permission.CATALOG_DELETE);
        assertThat(users.count()).isEqualTo(3);
    }

    private Role role(String name, Set<Permission> permissions) {
        var role = new Role();
        role.setName(name);
        role.setDescription("Rol anterior");
        role.setPermissions(new HashSet<>(permissions));
        return roles.saveAndFlush(role);
    }

    private User account(String email, Role role) {
        var user = new User();
        user.setEmail(email);
        user.setPasswordHash("existing-hash");
        user.setActive(true);
        users.saveAndFlush(user);
        var assignment = new UserRole();
        assignment.setUser(user);
        assignment.setRole(role);
        assignments.saveAndFlush(assignment);
        return user;
    }
}
