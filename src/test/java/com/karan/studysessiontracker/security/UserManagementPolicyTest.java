package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserManagementPolicyTest {

    private final User user = new User(1L, "user", "x", Role.USER);
    private final User otherUser = new User(2L, "other", "x", Role.USER);
    private final User admin = new User(3L, "admin", "x", Role.ADMIN);
    private final User otherAdmin = new User(4L, "admin2", "x", Role.ADMIN);
    private final User superAdmin = new User(5L, "owner", "x", Role.SUPER_ADMIN);
    private final User secondSuperAdmin = new User(6L, "owner2", "x", Role.SUPER_ADMIN);

    @Test
    void canManage_onlyStrictlyLowerRoles() {
        assertTrue(UserManagementPolicy.canManage(admin, user));
        assertTrue(UserManagementPolicy.canManage(superAdmin, user));
        assertTrue(UserManagementPolicy.canManage(superAdmin, admin));

        assertFalse(UserManagementPolicy.canManage(user, otherUser));
        assertFalse(UserManagementPolicy.canManage(admin, otherAdmin));
        assertFalse(UserManagementPolicy.canManage(admin, superAdmin));
    }

    @Test
    void canManage_neverYourself_andNeverASuperAdmin() {
        assertFalse(UserManagementPolicy.canManage(admin, admin));
        assertFalse(UserManagementPolicy.canManage(superAdmin, superAdmin));
        assertFalse(UserManagementPolicy.canManage(superAdmin, secondSuperAdmin));
    }

    @Test
    void requireCanAssignRole_allowsOnlySuperAdminAssigningUserOrAdmin() {
        assertDoesNotThrow(() -> UserManagementPolicy.requireCanAssignRole(superAdmin, user, Role.ADMIN));
        assertDoesNotThrow(() -> UserManagementPolicy.requireCanAssignRole(superAdmin, admin, Role.USER));

        assertThrows(UnauthorizedAccessException.class,
                () -> UserManagementPolicy.requireCanAssignRole(admin, user, Role.ADMIN));
        assertThrows(UnauthorizedAccessException.class,
                () -> UserManagementPolicy.requireCanAssignRole(superAdmin, user, Role.SUPER_ADMIN));
        assertThrows(UnauthorizedAccessException.class,
                () -> UserManagementPolicy.requireCanAssignRole(superAdmin, superAdmin, Role.USER));
    }
}
