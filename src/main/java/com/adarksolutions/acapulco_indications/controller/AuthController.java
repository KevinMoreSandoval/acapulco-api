package com.adarksolutions.acapulco_indications.controller;

import java.util.TreeSet;
import java.util.EnumSet;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.security.authentication.BadCredentialsException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import com.adarksolutions.acapulco_indications.dto.request.LoginRequest;
import com.adarksolutions.acapulco_indications.dto.response.LoginResponse;
import com.adarksolutions.acapulco_indications.security.TokenService;
import com.adarksolutions.acapulco_indications.dto.response.AuthenticatedUserResponse;
import com.adarksolutions.acapulco_indications.security.Permission;
import com.adarksolutions.acapulco_indications.repository.UserProfileRepository;
import com.adarksolutions.acapulco_indications.security.DatabasePrincipal;

@RestController
public class AuthController {
    private final TokenService tokens;
    private final UserProfileRepository profiles;

    public AuthController(TokenService tokens, UserProfileRepository profiles) {
        this.tokens = tokens;
        this.profiles = profiles;
    }

    @PostMapping("/api/v1/auth/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(tokens.login(body, request.getRemoteAddr()));
    }

    @PostMapping("/api/v1/auth/logout")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String authorization) {
        if (!authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new BadCredentialsException("Credenciales inválidas");
        }
        tokens.logout(authorization.substring(7));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/api/v1/auth/me")
    public ResponseEntity<AuthenticatedUserResponse> current(Authentication authentication) {
        var roles = new TreeSet<String>();
        var permissions = EnumSet.noneOf(Permission.class);
        var authorities = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority()).collect(Collectors.toSet());
        authorities.forEach(value -> {
            if (value.startsWith("ROLE_")) {
                roles.add(value.substring(5));
            }
        });
        for (Permission permission : Permission.values()) {
            if (authorities.contains(permission.name())) {
                permissions.add(permission);
            }
        }
        var profile = authentication.getPrincipal() instanceof DatabasePrincipal principal
                ? profiles.findById(principal.getUserId()).orElse(null) : null;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new AuthenticatedUserResponse(authentication.getName(), roles, permissions,
                        profile == null ? null : profile.getFirstName(), profile == null ? null : profile.getLastName(),
                        profile == null ? null : profile.getProfileImageUrl()));
    }
}
