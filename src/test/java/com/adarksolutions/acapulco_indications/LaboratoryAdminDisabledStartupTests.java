package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import com.adarksolutions.acapulco_indications.repository.UserRepository;

@SpringBootTest(properties = {
        "app.bootstrap.lab-admin.enabled=false",
        "app.bootstrap.lab-admin.email=disabled-lab@example.com",
        "app.bootstrap.lab-admin.password=disabled-laboratory-password"
})
class LaboratoryAdminDisabledStartupTests {
    @Autowired UserRepository users;

    @Test
    void disabledBootstrapDoesNotCreateLaboratoryAccountEvenWithCredentials() {
        assertThat(users.findByEmailIgnoreCase("disabled-lab@example.com")).isEmpty();
        assertThat(users.findByEmailIgnoreCase("api-test@example.com")).isPresent();
        assertThat(users.count()).isEqualTo(1);
    }
}
