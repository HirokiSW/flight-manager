package com.hiroki.flight_manager.security.dto;

import com.hiroki.flight_manager.user.AccountRole;
import java.util.UUID;

public record AppUserPrincipal(
        UUID id,
        String email,
        AccountRole role
) {
    public boolean isAdmin() {
        return role == AccountRole.ADMIN;
    }
}
