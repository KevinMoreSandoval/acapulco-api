package com.adarksolutions.acapulco_indications.security;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.repository.UserRepository;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private final UserRepository users;

    public DatabaseUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        var user = users.findByEmailIgnoreCase(username.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
        Set<String> authorities = new HashSet<>();
        user.getRoles().forEach(assignment -> {
            var role = assignment.getRole();
            authorities.add("ROLE_" + role.getName());
            role.getPermissions().forEach(permission -> authorities.add(permission.name()));
        });
        var details = User.withUsername(user.getEmail()).password(user.getPasswordHash())
                .disabled(!user.isActive()).authorities(authorities.toArray(String[]::new)).build();
        return new DatabasePrincipal(user.getId(), details);
    }
}
