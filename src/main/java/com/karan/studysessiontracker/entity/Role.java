package com.karan.studysessiontracker.entity;

/**
 * Access level of an account. Each role includes everything the one before it can do
 * (see the RoleHierarchy bean in SecurityConfig).
 */
public enum Role {
    USER,
    ADMIN,
    SUPER_ADMIN;

    public boolean isAtLeast(Role other) {
        return this.ordinal() >= other.ordinal();
    }
}
