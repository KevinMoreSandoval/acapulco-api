package com.adarksolutions.acapulco_indications.config;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI apiDocumentation(@Value("${app.auth.basic-enabled:false}")
            boolean basicEnabled) {
        var documentation = new OpenAPI()
                .info(new Info().title("Acapulco Indications API").version("v1")
                        .description("Consulta pública de análisis e indicaciones. "
                                + "Las operaciones protegidas requieren los permisos asignados a los roles del usuario."))
                .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer")
                                .description("Token obtenido mediante POST /api/v1/auth/login.")));
        if (basicEnabled) {
            documentation.getComponents().addSecuritySchemes("basicAuth", new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP).scheme("basic")
                    .description("Compatibilidad temporal con clientes HTTP Basic."));
            documentation.addSecurityItem(new SecurityRequirement().addList("basicAuth"));
        }
        return documentation.addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    @Bean
    OpenApiCustomizer publicReadDocumentation() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().forEach((path, item) -> {
                if (path.equals("/api/v1/auth/login") && item.getPost() != null) {
                    item.getPost().setSecurity(List.of());
                }
                if (path.equals("/api/v1/auth/logout") && item.getPost() != null) {
                    item.getPost().setSecurity(List.of(new SecurityRequirement().addList("bearerAuth")));
                }
                if (path.startsWith("/api/v1/laboratory-analyses/") && path.endsWith("/views")
                        && item.getPost() != null) {
                    item.getPost().setSecurity(List.of());
                }
                boolean publicResource = List.of("/api/v1/analysis-types",
                        "/api/v1/sample-types",
                        "/api/v1/laboratory-analyses")
                        .stream().anyMatch(root -> path.equals(root) || path.startsWith(root + "/"));
                if (publicResource) {
                    if (item.getGet() != null) {
                        item.getGet().setSecurity(List.of());
                    }
                    if (item.getHead() != null) {
                        item.getHead().setSecurity(List.of());
                    }
                }
            });
        };
    }
}
