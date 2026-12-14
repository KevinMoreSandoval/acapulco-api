package com.adarksolutions.acapulco_indications.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import com.adarksolutions.acapulco_indications.security.BearerTokenFilter;
import com.adarksolutions.acapulco_indications.security.TokenService;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import com.adarksolutions.acapulco_indications.security.Permission;
import static com.adarksolutions.acapulco_indications.security.Permission.*;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, DaoAuthenticationProvider provider, TokenService tokens,
            @Value("${app.auth.basic-enabled:false}") boolean basicEnabled) throws Exception {
        AuthenticationEntryPoint entryPoint = (request, response, exception) -> {
            response.setStatus(401);
            response.setHeader("WWW-Authenticate", "Bearer");
            response.setContentType("application/problem+json;charset=UTF-8");
            response.getWriter().write("{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Credenciales inválidas\"}");
        };
        String[] publicReadPaths = {
                "/api/v1/sample-types", "/api/v1/sample-types/**",
                "/api/v1/analysis-types", "/api/v1/analysis-types/**",
                "/api/v1/laboratory-analyses", "/api/v1/laboratory-analyses/**"
        };
        String[] userPaths = {"/api/v1/users", "/api/v1/users/**"};
        String[] rolePaths = {"/api/v1/roles", "/api/v1/roles/**"};
        http
                .authenticationProvider(provider)
                // Only explicit Authorization headers authenticate; no cookies or HTTP sessions.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/problem+json;charset=UTF-8");
                            response.getWriter().write("{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Acceso denegado\"}");
                        }))
                .addFilterBefore(new BearerTokenFilter(tokens, entryPoint), BasicAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/password-setup").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/laboratory-analyses/*/views").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/statistics/views/public-ranking").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/statistics/views/public-ranking").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/statistics/views").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/statistics/views").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/statistics/dashboard").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/statistics/dashboard").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, publicReadPaths).permitAll()
                        .requestMatchers(HttpMethod.HEAD, publicReadPaths).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/audit-logs", "/api/v1/audit-logs/**")
                            .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/audit-logs", "/api/v1/audit-logs/**")
                            .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/permissions").access(superAdminPermission(ROLES_READ))
                        .requestMatchers(HttpMethod.GET, "/api/v1/user-management").access(superAdminPermission(USERS_READ))
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/user-management").access(superAdminPermission(USERS_READ))
                        .requestMatchers(HttpMethod.POST, "/api/v1/user-management").access(AuthorizationManagers.allOf(
                                superAdminPermission(USERS_CREATE), superAdminPermission(USER_ROLES_MANAGE)))
                        .requestMatchers(HttpMethod.POST, "/api/v1/user-management/*/invitation").access(AuthorizationManagers.allOf(
                                superAdminPermission(USERS_CREATE), superAdminPermission(USER_ROLES_MANAGE)))
                        .requestMatchers(HttpMethod.PUT, "/api/v1/user-management/*").access(AuthorizationManagers.allOf(
                                superAdminPermission(USERS_UPDATE), superAdminPermission(USER_ROLES_MANAGE)))
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/user-management/*").access(AuthorizationManagers.allOf(
                                superAdminPermission(USERS_DELETE), superAdminPermission(USER_ROLES_MANAGE)))
                        .requestMatchers(HttpMethod.GET, userPaths).access(superAdminPermission(USERS_READ))
                        .requestMatchers(HttpMethod.HEAD, userPaths).access(superAdminPermission(USERS_READ))
                        .requestMatchers(HttpMethod.GET, rolePaths).access(superAdminPermission(ROLES_READ))
                        .requestMatchers(HttpMethod.HEAD, rolePaths).access(superAdminPermission(ROLES_READ))
                        .requestMatchers("/api/v1/users/*/roles", "/api/v1/users/*/roles/**")
                            .access(superAdminPermission(USER_ROLES_MANAGE))
                        .requestMatchers("/api/v1/roles/*/permissions")
                            .access(superAdminPermission(ROLES_PERMISSIONS_MANAGE))
                        .requestMatchers(HttpMethod.POST, userPaths).access(superAdminPermission(USERS_CREATE))
                        .requestMatchers(HttpMethod.PUT, userPaths).access(superAdminPermission(USERS_UPDATE))
                        .requestMatchers(HttpMethod.DELETE, userPaths).access(superAdminPermission(USERS_DELETE))
                        .requestMatchers(HttpMethod.POST, rolePaths).access(superAdminPermission(ROLES_CREATE))
                        .requestMatchers(HttpMethod.PUT, rolePaths).access(superAdminPermission(ROLES_UPDATE))
                        .requestMatchers(HttpMethod.DELETE, rolePaths).access(superAdminPermission(ROLES_DELETE))
                        .requestMatchers(HttpMethod.PUT, "/api/v1/laboratory-analyses/*/publication")
                            .hasAuthority(CATALOG_PUBLISH.name())
                        .requestMatchers(HttpMethod.PUT, "/api/v1/laboratory-analyses/*/restoration")
                            .access(superAdminPermission(CATALOG_DELETE))
                        .requestMatchers(HttpMethod.POST, publicReadPaths).hasAuthority(CATALOG_CREATE.name())
                        .requestMatchers(HttpMethod.PUT, publicReadPaths).hasAuthority(CATALOG_UPDATE.name())
                        .requestMatchers(HttpMethod.DELETE, publicReadPaths).hasAuthority(CATALOG_DELETE.name())
                        .anyRequest().denyAll());
        if (basicEnabled) {
            http.httpBasic(Customizer.withDefaults());
        }
        return http.build();
    }

    private AuthorizationManager<RequestAuthorizationContext> superAdminPermission(Permission permission) {
        return AuthorizationManagers.allOf(
                AuthorityAuthorizationManager.<RequestAuthorizationContext>hasRole("SUPER_ADMIN"),
                AuthorityAuthorizationManager.<RequestAuthorizationContext>hasAuthority(permission.name()));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    DaoAuthenticationProvider databaseAuthentication(UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }
}

