package com.hiroki.flight_manager.security;

public final class AccessRules {

    private AccessRules() {
    }

    public static final String ADMIN = "hasRole('ADMIN')";
    public static final String CUSTOMER = "hasRole('CUSTOMER')";
}
