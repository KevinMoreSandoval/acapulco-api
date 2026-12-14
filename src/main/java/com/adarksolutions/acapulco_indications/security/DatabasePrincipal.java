package com.adarksolutions.acapulco_indications.security;

import java.util.UUID;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

public class DatabasePrincipal extends User {
    private static final long serialVersionUID = 1L;
    private final UUID userId;

    public DatabasePrincipal(UUID userId, UserDetails details) {
        super(details.getUsername(), details.getPassword(), details.isEnabled(),
                details.isAccountNonExpired(), details.isCredentialsNonExpired(),
                details.isAccountNonLocked(), details.getAuthorities());
        this.userId = userId;
    }

    public UUID getUserId() {
        return userId;
    }
}
