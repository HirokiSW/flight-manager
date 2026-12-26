package com.hiroki.flight_manager.config;

import com.hiroki.flight_manager.user.AccountRole;
import com.hiroki.flight_manager.user.AppUser;
import com.hiroki.flight_manager.user.AppUserRepository;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrap implements ApplicationRunner {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrap(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            Clock clock,
            @Value("${app.admin.email}") String adminEmail,
            @Value("${app.admin.password}") String adminPassword
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = adminEmail == null ? "" : adminEmail.trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty()) {
            throw new IllegalStateException("ADMIN_EMAIL must not be blank");
        }
        if (adminPassword == null || adminPassword.isEmpty()) {
            throw new IllegalStateException("ADMIN_PASSWORD must not be blank");
        }

        AppUser existing = appUserRepository.findByEmail(email).orElse(null);
        if (existing != null) {
            if (existing.getAccountRole() != AccountRole.ADMIN) {
                existing.promoteToAdmin();
                appUserRepository.save(existing);
            }
            return;
        }

        AppUser admin = new AppUser(
            UUID.randomUUID(),
            email,
            passwordEncoder.encode(adminPassword),
            AccountRole.ADMIN,
            clock.instant()
        );
        appUserRepository.save(admin);
    }
}
