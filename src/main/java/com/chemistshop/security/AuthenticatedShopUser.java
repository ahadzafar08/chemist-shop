package com.chemistshop.security;

import java.util.Map;
import java.util.Set;

public record AuthenticatedShopUser(String subject, String username, String shopId, Set<ShopRole> roles) {

    public static AuthenticatedShopUser fromClaims(Map<String, Object> claims, String configuredShopId) {
        String subject = stringClaim(claims, "sub");
        String username = stringClaim(claims, "preferred_username");
        String shopId = stringClaim(claims, "shop_id");
        Object realmAccess = claims.get("realm_access");
        Set<ShopRole> roles = Set.of();

        if (realmAccess instanceof Map<?, ?> realmAccessClaims
                && realmAccessClaims.get("roles") instanceof Iterable<?> roleClaims) {
            roles = ShopRole.fromClaims(roleClaims);
        }

        if (subject == null || username == null || configuredShopId == null || configuredShopId.isBlank()
                || !configuredShopId.equals(shopId) || roles.size() != 1) {
            return null;
        }

        return new AuthenticatedShopUser(subject, username, shopId, roles);
    }

    private static String stringClaim(Map<String, Object> claims, String name) {
        Object value = claims.get(name);
        return value instanceof String stringValue && !stringValue.isBlank() ? stringValue : null;
    }
}
