package com.hiroki.flight_manager.security.dto;

import com.hiroki.flight_manager.user.AccountRole;
import java.time.Instant;

public record LoginResponse(
        String token,
        Instant expiresAt,
        AccountRole role
) {}
