package com.chemistshop.security;

import java.util.EnumSet;
import java.util.Set;

public enum ShopRole {
    OWNER,
    STAFF;

    static Set<ShopRole> fromClaims(Iterable<?> roleClaims) {
        EnumSet<ShopRole> roles = EnumSet.noneOf(ShopRole.class);
        for (Object roleClaim : roleClaims) {
            if (roleClaim instanceof String roleName) {
                try {
                    roles.add(ShopRole.valueOf(roleName));
                } catch (IllegalArgumentException ignored) {
                    // Ignore roles belonging to other parts of the identity provider.
                }
            }
        }
        return Set.copyOf(roles);
    }
}
