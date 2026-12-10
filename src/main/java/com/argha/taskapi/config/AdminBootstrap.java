package com.argha.taskapi.config;

import com.argha.taskapi.model.Role;
import com.argha.taskapi.model.User;
import com.argha.taskapi.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first ADMIN account at start-up when ADMIN_EMAIL and ADMIN_PASSWORD are set.
 * Registration through /auth/register always creates USER accounts, so this is the only way
 * an ADMIN comes into existence (after that, an admin can promote others via PATCH /admin/users/{id}/role).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            return;
        }
        if (adminPassword.length() < 12) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least 12 characters");
        }
        userRepository.findByEmail(adminEmail).ifPresentOrElse(existing -> {
            if (!Role.ADMIN.equals(existing.getRole())) {
                existing.setRole(Role.ADMIN);
                userRepository.save(existing);
                log.info("Promoted existing user {} to ADMIN", adminEmail);
            }
        }, () -> {
            User admin = new User();
            admin.setUsername("admin");
            admin.setEmail(adminEmail);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setRole(Role.ADMIN);
            userRepository.save(admin);
            log.info("Created ADMIN account {}", adminEmail);
        });
    }
}
