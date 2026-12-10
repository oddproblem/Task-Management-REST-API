package com.argha.taskapi.model;

/**
 * Role names stored on {@link User#getRole()}. Spring Security sees them as
 * authorities with the {@code ROLE_} prefix, so {@code hasRole('ADMIN')} matches {@link #ADMIN}.
 */
public final class Role {

    public static final String USER = "USER";
    public static final String ADMIN = "ADMIN";

    private Role() {
    }

    public static boolean isValid(String role) {
        return USER.equals(role) || ADMIN.equals(role);
    }
}
