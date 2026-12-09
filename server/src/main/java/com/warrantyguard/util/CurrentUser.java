package com.warrantyguard.util;

import com.warrantyguard.entity.Enums.Role;
import com.warrantyguard.entity.User;
import com.warrantyguard.exception.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Helper that returns the logged-in application user from the Spring Security context. */
public final class CurrentUser {
    private CurrentUser() {}

    public static User get() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof User u)) throw ApiException.unauthorized("Not authenticated");
        return u;
    }

    public static boolean isStaff(User u) { return u.getRole() != Role.CUSTOMER; }
}
