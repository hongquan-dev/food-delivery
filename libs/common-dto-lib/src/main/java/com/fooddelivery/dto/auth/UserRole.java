package com.fooddelivery.dto.auth;

/**
 * Role of an account, one per account. The enum name is the value everywhere a role travels: the {@code users.role}
 * column of auth-service, the {@code role} claim of the access token, the {@code X-User-Role} header the gateway
 * forwards and the {@code <roles>} tag of {@code api-routes.xml}.
 *
 * <p>Names are stored in the database and inside issued tokens, so an existing name is never renamed or removed; a new
 * role is a new constant (and a migration that widens the {@code CHECK} constraint of {@code users.role}).
 */
public enum UserRole {

    // Default role of every account created by public registration
    CUSTOMER,
    RESTAURANT_OWNER,
    DRIVER,
    ADMIN;

    // Role with exactly this name, case-sensitive, e.g. "RESTAURANT_OWNER" -> RESTAURANT_OWNER. null if the name is
    // null or not a role, e.g. "restaurant_owner", so a missing or forged header never throws
    public static UserRole fromName(String name) {
        if (name == null) {
            return null;
        }
        for (UserRole role : values()) {
            if (role.name().equals(name)) {
                return role;
            }
        }
        return null;
    }
}
