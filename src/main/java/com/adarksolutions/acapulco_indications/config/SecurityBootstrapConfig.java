package com.adarksolutions.acapulco_indications.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.adarksolutions.acapulco_indications.service.SecurityBootstrapService;

@Configuration
public class SecurityBootstrapConfig {
    @Bean
    ApplicationRunner initializeSecurity(SecurityBootstrapService bootstrap,
            @Value("${app.bootstrap.enabled:true}") boolean enabled,
            @Value("${app.bootstrap.admin.email:admin@acapulco.local}") String email,
            @Value("${app.bootstrap.admin.password:}") String password,
            @Value("${app.bootstrap.lab-admin.enabled:false}") boolean labEnabled,
            @Value("${app.bootstrap.lab-admin.email:}") String labEmail,
            @Value("${app.bootstrap.lab-admin.password:}") String labPassword) {
        return args -> {
            if (enabled) {
                bootstrap.initialize(email, password);
                if (labEnabled) {
                    bootstrap.initializeLaboratoryAdmin(labEmail, labPassword);
                }
            }
        };
    }
}
