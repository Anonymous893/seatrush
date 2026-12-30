package com.seatrush.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

public record CurrentUser(String id, String email, String name, boolean admin) {

    public static CurrentUser from(Jwt jwt) {
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        boolean admin = realm != null && realm.get("roles") instanceof List<?> roles && roles.contains("admin");
        String email = jwt.getClaimAsString("email");
        String name = jwt.getClaimAsString("name");
        return new CurrentUser(jwt.getSubject(), email, name != null ? name : email, admin);
    }

    /** Admins can act on anything, everyone else only on what they own. */
    public boolean canManage(String ownerId) {
        return admin || id.equals(ownerId);
    }
}
