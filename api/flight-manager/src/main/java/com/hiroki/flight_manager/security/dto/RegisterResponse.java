package com.hiroki.flight_manager.security.dto;

import com.hiroki.flight_manager.user.AccountRole;
import java.util.UUID;

public record RegisterResponse(
        UUID id,
        String email,
        AccountRole role
) {}
