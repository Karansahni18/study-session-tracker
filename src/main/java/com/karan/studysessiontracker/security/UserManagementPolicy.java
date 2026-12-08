package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;

/**
 * Who may act on whom. Kept free of Spring so the rules can be read and tested on their own.
 * <ul>
 *   <li>Nobody manages their own account through the admin area.</li>
 *   <li>You can only manage accounts of a strictly lower role: an admin manages users,
 *       the super admin manages users and admins.</li>
 *   <li>A super admin account is never changed through the API, so the last one cannot be lost.</li>
 * </ul>
 */
public final class UserManagementPolicy {

    private UserManagementPolicy() {
    }

    public static boolean canManage(User actor, User target) {
        return !actor.getId().equals(target.getId())
                && target.getRole() != Role.SUPER_ADMIN
                && actor.getRole().ordinal() > target.getRole().ordinal();
    }

    public static void requireCanManage(User actor, User target) {
        if (actor.getId().equals(target.getId())) {
            throw new UnauthorizedAccessException("You cannot change your own account from the admin area");
        }
        if (!canManage(actor, target)) {
            throw new UnauthorizedAccessException("You do not have permission to manage this account");
        }
    }

    /** Only the super admin assigns roles, and only USER or ADMIN can be assigned. */
    public static void requireCanAssignRole(User actor, User target, Role newRole) {
        requireCanManage(actor, target);
        if (actor.getRole() != Role.SUPER_ADMIN) {
            throw new UnauthorizedAccessException("Only the super admin can change roles");
        }
        if (newRole == Role.SUPER_ADMIN) {
            throw new UnauthorizedAccessException("The super admin role cannot be assigned");
        }
    }
}
