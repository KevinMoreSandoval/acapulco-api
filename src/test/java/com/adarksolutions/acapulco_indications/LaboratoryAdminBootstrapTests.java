package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;
import com.adarksolutions.acapulco_indications.repository.UserRoleRepository;
import com.adarksolutions.acapulco_indications.repository.AuditLogRepository;
import com.adarksolutions.acapulco_indications.security.Permission;
import com.adarksolutions.acapulco_indications.service.SecurityBootstrapService;

@SpringBootTest(properties = "app.bootstrap.enabled=false")
@Transactional
class LaboratoryAdminBootstrapTests {
    @Autowired SecurityBootstrapService bootstrap;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleRepository assignments;
    @Autowired PasswordEncoder encoder;
    @Autowired AuditLogRepository audits;

    @Test
    void createsAnAdminAccountEvenWhenSuperadminAlreadyExists() {
        bootstrap.initialize("owner@example.com", "owner-test-password");
        var owner = users.findByEmailIgnoreCase("owner@example.com").orElseThrow();
        String ownerHash = owner.getPasswordHash();
        bootstrap.initializeLaboratoryAdmin(" Laboratory@Example.com ", "laboratory-test-password");
        var laboratory = users.findByEmailIgnoreCase("laboratory@example.com").orElseThrow();
        assertThat(users.count()).isEqualTo(2);
        assertThat(laboratory.isActive()).isTrue();
        assertThat(encoder.matches("laboratory-test-password", laboratory.getPasswordHash())).isTrue();
        assertThat(assignments.findByUser_IdIn(List.of(laboratory.getId())))
                .extracting(assignment -> assignment.getRole().getName()).containsExactly("ADMIN");
        assertThat(owner.getPasswordHash()).isEqualTo(ownerHash);
        assertThat(roles.findByName("ADMIN").orElseThrow().getPermissions())
                .contains(Permission.CATALOG_CREATE).doesNotContain(Permission.USERS_CREATE);
    }

    @Test
    void restartPreservesPasswordsDisabledAccountsPermissionsAndAuditCount() {
        bootstrap.initialize("owner@example.com", "owner-test-password");
        bootstrap.initializeLaboratoryAdmin("laboratory@example.com", "laboratory-test-password");
        var laboratory = users.findByEmailIgnoreCase("laboratory@example.com").orElseThrow();
        String hash = laboratory.getPasswordHash();
        laboratory.setActive(false);
        users.saveAndFlush(laboratory);
        var admin = roles.findByName("ADMIN").orElseThrow();
        admin.getPermissions().remove(Permission.CATALOG_DELETE);
        roles.saveAndFlush(admin);
        long auditCount = audits.count((root, query, builder) -> builder.conjunction());

        bootstrap.initialize("owner@example.com", "changed-owner-password");
        bootstrap.initializeLaboratoryAdmin("LABORATORY@example.com", "changed-laboratory-password");
        bootstrap.initializeLaboratoryAdmin("laboratory@example.com", "");
        assertThat(users.count()).isEqualTo(2);
        assertThat(laboratory.getPasswordHash()).isEqualTo(hash);
        assertThat(laboratory.isActive()).isFalse();
        assertThat(admin.getPermissions()).doesNotContain(Permission.CATALOG_DELETE);
        assertThat(audits.count((root, query, builder) -> builder.conjunction())).isEqualTo(auditCount);
    }

    @Test
    void blankConfigurationDoesNotCreateAnotherAccount() {
        bootstrap.initialize("owner@example.com", "owner-test-password");
        bootstrap.initializeLaboratoryAdmin("", "");
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void doesNotReuseSuperadminEmailOrChangeItsRoles() {
        bootstrap.initialize("owner@example.com", "owner-test-password");
        assertThatThrownBy(() -> bootstrap.initializeLaboratoryAdmin("OWNER@example.com", "laboratory-test-password"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("sin rol ADMIN");
        var owner = users.findByEmailIgnoreCase("owner@example.com").orElseThrow();
        assertThat(assignments.findByUser_IdIn(List.of(owner.getId())))
                .extracting(assignment -> assignment.getRole().getName()).containsExactly("SUPER_ADMIN");
    }

    @Test
    void requiresValidIndependentCredentials() {
        assertThatThrownBy(() -> bootstrap.initializeLaboratoryAdmin("", "laboratory-test-password"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("LAB_ADMIN_EMAIL");
        assertThatThrownBy(() -> bootstrap.initializeLaboratoryAdmin("not-an-email", "laboratory-test-password"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("LAB_ADMIN_EMAIL");
        assertThatThrownBy(() -> bootstrap.initializeLaboratoryAdmin("laboratory@example.com", "short"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("LAB_ADMIN_PASSWORD");
        assertThatThrownBy(() -> bootstrap.initializeLaboratoryAdmin("laboratory@example.com", "é".repeat(40)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("LAB_ADMIN_PASSWORD");
        assertThat(users.count()).isZero();
    }
}
