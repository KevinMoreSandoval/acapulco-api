package com.adarksolutions.acapulco_indications.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.adarksolutions.acapulco_indications.dto.request.LoginRequest;
import com.adarksolutions.acapulco_indications.dto.response.LoginResponse;
import com.adarksolutions.acapulco_indications.entity.AccessToken;
import com.adarksolutions.acapulco_indications.repository.AccessTokenRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;

@Service
public class TokenService {
    private static final Logger LOG = LoggerFactory.getLogger(TokenService.class);
    private final AccessTokenRepository tokens;
    private final UserRepository users;
    private final DatabaseUserDetailsService details;
    private final PasswordEncoder encoder;
    private final LoginRateLimiter limiter;
    private final Clock clock;
    private final Duration lifetime;
    private final SecureRandom random = new SecureRandom();
    private final String dummyPassword;

    public TokenService(AccessTokenRepository tokens, UserRepository users, DatabaseUserDetailsService details,
            PasswordEncoder encoder, LoginRateLimiter limiter, Clock clock,
            @Value("${app.auth.token-lifetime:PT30M}") Duration lifetime) {
        if (lifetime.compareTo(Duration.ofMinutes(1)) < 0 || lifetime.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("app.auth.token-lifetime debe estar entre PT1M y PT24H");
        }
        this.tokens = tokens;
        this.users = users;
        this.details = details;
        this.encoder = encoder;
        this.limiter = limiter;
        this.clock = clock;
        this.lifetime = lifetime;
        this.dummyPassword = encoder.encode(randomToken());
    }

    @Transactional
    public LoginResponse login(LoginRequest request, String address) {
        // Do not put password values in Bean Validation exceptions, which frameworks may log.
        if (request.password() == null || request.password().isBlank() || request.password().length() > 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La contraseña es obligatoria y admite hasta 1024 caracteres.");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        limiter.acquire(email, address);
        DatabasePrincipal principal = null;
        try {
            principal = (DatabasePrincipal) details.loadUserByUsername(email);
        } catch (UsernameNotFoundException ignored) {
            // Perform the same expensive password verification for nonexistent accounts.
        }
        boolean matches = encoder.matches(request.password(), principal == null ? dummyPassword : principal.getPassword());
        if (!matches || principal == null || !principal.isEnabled()) {
            LOG.info("Login rechazado desde {}", address);
            throw invalidCredentials();
        }
        String token = randomToken();
        var now = clock.instant();
        tokens.deleteExpired(now);
        var stored = new AccessToken();
        stored.setTokenHash(digest(token));
        stored.setUserId(principal.getUserId());
        stored.setCredentialFingerprint(digest(principal.getPassword()));
        stored.setExpiresAt(now.plus(lifetime));
        tokens.save(stored);
        LOG.info("Login correcto para usuario {}", principal.getUserId());
        return new LoginResponse(token, "Bearer", stored.getExpiresAt(), lifetime.toSeconds());
    }

    @Transactional(readOnly = true)
    public DatabasePrincipal authenticate(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            throw invalidCredentials();
        }
        var stored = tokens.findById(digest(token)).orElseThrow(TokenService::invalidCredentials);
        if (!stored.getExpiresAt().isAfter(clock.instant())) {
            throw invalidCredentials();
        }
        var user = users.findById(stored.getUserId()).orElseThrow(TokenService::invalidCredentials);
        if (!user.isActive() || !stored.getCredentialFingerprint().equals(digest(user.getPasswordHash()))) {
            throw invalidCredentials();
        }
        return (DatabasePrincipal) details.loadUserByUsername(user.getEmail());
    }

    @Transactional
    public void logout(String token) {
        tokens.revoke(digest(token));
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Credenciales inválidas");
    }
}
