package com.adarksolutions.acapulco_indications.service;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import com.adarksolutions.acapulco_indications.entity.PasswordSetupInvitation;
import com.adarksolutions.acapulco_indications.entity.User;
import com.adarksolutions.acapulco_indications.repository.PasswordSetupInvitationRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;
import com.adarksolutions.acapulco_indications.security.TokenService;
import com.adarksolutions.acapulco_indications.security.LoginRateLimiter;

@Service
public class PasswordSetupService {
    private final PasswordSetupInvitationRepository invitations;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final InvitationMailer mailer;
    private final AuditRecorder audit;
    private final Clock clock;
    private final String publicUrl;
    private final Duration lifetime;
    private final SecureRandom random = new SecureRandom();
    // Separate buckets from login attempts. The API uses its direct peer address.
    private final LoginRateLimiter limiter;

    public PasswordSetupService(PasswordSetupInvitationRepository invitations, UserRepository users,
            PasswordEncoder encoder, InvitationMailer mailer, AuditRecorder audit, Clock clock,
            @Value("${app.invitation.public-url:}") String publicUrl,
            @Value("${app.invitation.lifetime:PT24H}") Duration lifetime) {
        if (lifetime.compareTo(Duration.ofHours(1)) < 0 || lifetime.compareTo(Duration.ofHours(72)) > 0)
            throw new IllegalArgumentException("La vigencia de invitación debe estar entre PT1H y PT72H.");
        this.invitations = invitations; this.users = users; this.encoder = encoder; this.mailer = mailer;
        this.audit = audit; this.clock = clock; this.publicUrl = publicUrl; this.lifetime = lifetime;
        this.limiter = new LoginRateLimiter(clock);
    }

    @Transactional
    public void invite(UUID userId, String firstName) {
        var user = users.findByIdForUpdate(userId).orElseThrow(this::invalid);
        issue(user, firstName);
    }

    @Transactional(readOnly = true)
    public java.util.Set<UUID> pendingUsers(java.util.List<User> accounts) {
        var byId = accounts.stream().collect(java.util.stream.Collectors.toMap(User::getId, user -> user));
        return invitations.findAllById(byId.keySet()).stream().filter(entry -> pending(entry, byId.get(entry.getUserId())))
                .map(PasswordSetupInvitation::getUserId).collect(java.util.stream.Collectors.toSet());
    }

    @Transactional
    public void resend(UUID userId) {
        var user = users.findByIdForUpdate(userId).orElseThrow(this::invalid);
        var current = invitations.findById(userId).orElseThrow(this::invalid);
        if (!pending(current, user)) throw invalid();
        if (current.getSentAt().plusSeconds(60).isAfter(clock.instant()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Espera un minuto antes de reenviar la invitación.");
        issue(user, user.getProfile() == null ? "" : user.getProfile().getFirstName());
    }

    private void issue(User user, String firstName) {
        URI base;
        try { base = URI.create(publicUrl); } catch (IllegalArgumentException exception) { throw configuration(); }
        boolean local = "localhost".equals(base.getHost()) || "127.0.0.1".equals(base.getHost());
        if (base.getHost() == null || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null
                || !("https".equals(base.getScheme()) || local && "http".equals(base.getScheme()))
                || !(base.getPath().isEmpty() || base.getPath().equals("/"))) throw configuration();
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var entry = invitations.findById(user.getId()).orElseGet(PasswordSetupInvitation::new);
        entry.setUserId(user.getId()); entry.setTokenHash(TokenService.digest(raw));
        entry.setEmail(user.getEmail()); entry.setCredentialFingerprint(TokenService.digest(user.getPasswordHash()));
        entry.setSentAt(clock.instant()); entry.setExpiresAt(clock.instant().plus(lifetime)); entry.setConsumedAt(null);
        invitations.saveAndFlush(entry);
        // Fragment keeps the token out of HTTP request URLs, server logs and referrers.
        String link = base.resolve("/crear-contrasena").toString() + "#token=" + raw;
        mailer.send(user.getEmail(), firstName == null ? "" : firstName, link, lifetime.toHours());
    }

    @Transactional
    public void complete(String token, String password, String address) {
        boolean validToken = token != null && token.matches("[A-Za-z0-9_-]{43}");
        limiter.acquire(validToken ? token : "invalid", address);
        if (!validToken) throw invalid();
        if (password == null || password.isBlank() || password.length() < 12 || password.length() > 128)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña debe tener entre 12 y 128 caracteres.");
        String hash = TokenService.digest(token);
        var candidate = invitations.findByTokenHash(hash).orElseThrow(this::invalid);
        var user = users.findByIdForUpdate(candidate.getUserId()).orElseThrow(this::invalid);
        // Refresh after locking the account: concurrent completion or resend must win atomically.
        var entry = invitations.findByTokenHash(hash).orElseThrow(this::invalid);
        if (!pending(entry, user) || !entry.getEmail().equals(user.getEmail()) || !entry.getExpiresAt().isAfter(clock.instant())) throw invalid();
        user.setPasswordHash(encoder.encode(password));
        entry.setConsumedAt(clock.instant());
        users.saveAndFlush(user); invitations.saveAndFlush(entry);
        audit.recordPasswordSetup(user.getId(), user.getEmail());
    }

    private boolean pending(PasswordSetupInvitation entry, User user) {
        return entry.getConsumedAt() == null && user.isActive()
                && entry.getCredentialFingerprint().equals(TokenService.digest(user.getPasswordHash()));
    }
    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "El enlace no es válido, venció o ya fue utilizado. Solicita una nueva invitación al administrador.");
    }
    private ResponseStatusException configuration() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Falta configurar la URL pública para enviar invitaciones.");
    }
}
