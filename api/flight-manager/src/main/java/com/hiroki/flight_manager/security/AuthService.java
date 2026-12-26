package com.hiroki.flight_manager.security;

import com.hiroki.flight_manager.common.exception.ConflictException;
import com.hiroki.flight_manager.security.dto.LoginRequest;
import com.hiroki.flight_manager.security.dto.LoginResponse;
import com.hiroki.flight_manager.security.dto.RegisterRequest;
import com.hiroki.flight_manager.security.dto.RegisterResponse;
import com.hiroki.flight_manager.user.AccountRole;
import com.hiroki.flight_manager.user.AppUser;
import com.hiroki.flight_manager.user.AppUserRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;

    public AuthService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            Clock clock
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = request.email();
        if (appUserRepository.existsByEmail(email)) {
            throw new ConflictException("EMAIL_TAKEN", "Email is already registered");
        }

        AppUser user = new AppUser(
            UUID.randomUUID(),
            email,
            passwordEncoder.encode(request.password()),
            AccountRole.CUSTOMER,
            clock.instant()
        );
        try {
            appUserRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("EMAIL_TAKEN", "Email is already registered");
        }
        return new RegisterResponse(user.getId(), user.getEmail(), user.getAccountRole());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        AppUser user = appUserRepository.findByEmail(request.email()).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }

        JwtService.IssuedToken issued = jwtService.generate(user.getId(), user.getAccountRole());
        return new LoginResponse(issued.token(), issued.expiresAt(), user.getAccountRole());
    }
}
