package com.chemistshop.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AuthenticatedShopUserTest {

    @Test
    void acceptsOneRecognizedRoleAndConfiguredShop() {
        AuthenticatedShopUser user = AuthenticatedShopUser.fromClaims(
                claims("shop-17", List.of("OWNER")), "shop-17");

        assertThat(user).isNotNull();
        assertThat(user.roles()).containsExactly(ShopRole.OWNER);
    }

    @Test
    void deniesMissingShopUnknownRoleOrAmbiguousRoles() {
        assertThat(AuthenticatedShopUser.fromClaims(
                claims(null, List.of("STAFF")), "shop-17")).isNull();
        assertThat(AuthenticatedShopUser.fromClaims(
                claims("shop-17", List.of("OTHER")), "shop-17")).isNull();
        assertThat(AuthenticatedShopUser.fromClaims(
                claims("shop-17", List.of("OWNER", "STAFF")), "shop-17")).isNull();
    }

    private static Map<String, Object> claims(String shopId, List<String> roles) {
        return Map.of(
                "sub", "user-1",
                "preferred_username", "shop-user",
                "shop_id", shopId == null ? "" : shopId,
                "realm_access", Map.of("roles", roles));
    }
}
