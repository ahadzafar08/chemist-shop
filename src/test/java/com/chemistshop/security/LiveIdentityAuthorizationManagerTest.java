package com.chemistshop.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AccessToken.TokenType;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import reactor.core.publisher.Mono;

class LiveIdentityAuthorizationManagerTest {

    private final ReactiveOAuth2AuthorizedClientManager authorizedClients =
            mock(ReactiveOAuth2AuthorizedClientManager.class);
    private final ReactiveJwtDecoder jwtDecoder = mock(ReactiveJwtDecoder.class);
    private final LiveIdentityAuthorizationManager manager =
            new LiveIdentityAuthorizationManager(authorizedClients, jwtDecoder, "shop-17");

    @Test
    void aNewTokenRoleIsUsedForEachProtectedRequest() {
        when(authorizedClients.authorize(any()))
                .thenReturn(Mono.just(client("owner-token")), Mono.just(client("staff-token")));
        when(jwtDecoder.decode("owner-token")).thenReturn(Mono.just(jwt("owner-token", "OWNER")));
        when(jwtDecoder.decode("staff-token")).thenReturn(Mono.just(jwt("staff-token", "STAFF")));

        assertThat(check("/api/owner/access").block().isGranted()).isTrue();
        assertThat(check("/api/owner/access").block().isGranted()).isFalse();
    }

    @Test
    void ownerAndStaffCanReachTheMedicinesArea() {
        when(authorizedClients.authorize(any()))
                .thenReturn(Mono.just(client("owner-token")), Mono.just(client("staff-token")));
        when(jwtDecoder.decode("owner-token")).thenReturn(Mono.just(jwt("owner-token", "OWNER")));
        when(jwtDecoder.decode("staff-token")).thenReturn(Mono.just(jwt("staff-token", "STAFF")));

        assertThat(check("/api/staff/medicines").block().isGranted()).isTrue();
        assertThat(check("/api/staff/medicines").block().isGranted()).isTrue();
    }

    @Test
    void onlyOwnerCanReachPurchasesWhileStaffCanReadBatchInventory() {
        when(authorizedClients.authorize(any()))
                .thenReturn(Mono.just(client("owner-token")), Mono.just(client("staff-token")),
                        Mono.just(client("owner-token")), Mono.just(client("staff-token")),
                        Mono.just(client("staff-token")), Mono.just(client("staff-token")),
                        Mono.just(client("owner-token")), Mono.just(client("staff-token")),
                        Mono.just(client("owner-token")), Mono.just(client("staff-token")),
                        Mono.just(client("staff-token")));
        when(jwtDecoder.decode("owner-token")).thenReturn(Mono.just(jwt("owner-token", "OWNER")));
        when(jwtDecoder.decode("staff-token")).thenReturn(Mono.just(jwt("staff-token", "STAFF")));

        assertThat(check("/api/owner/purchases").block().isGranted()).isTrue();
        assertThat(check("/api/owner/purchases").block().isGranted()).isFalse();
        assertThat(check("/api/owner/bills/123/cancel").block().isGranted()).isTrue();
        assertThat(check("/api/owner/bills/123/cancel").block().isGranted()).isFalse();
        assertThat(check("/api/staff/batches").block().isGranted()).isTrue();
        assertThat(check("/api/staff/bills").block().isGranted()).isTrue();
        assertThat(check("/api/owner/batches/123/adjustments").block().isGranted()).isTrue();
        assertThat(check("/api/owner/batches/123/adjustments").block().isGranted()).isFalse();
        assertThat(check("/api/owner/medicines/123/minimum-stock").block().isGranted()).isTrue();
        assertThat(check("/api/owner/medicines/123/minimum-stock").block().isGranted()).isFalse();
        assertThat(check("/api/staff/inventory/alerts").block().isGranted()).isTrue();
    }

    @Test
    void deniesTokenWithoutShopOrRecognizedRole() {
        when(authorizedClients.authorize(any())).thenReturn(Mono.just(client("invalid-token")));
        when(jwtDecoder.decode("invalid-token")).thenReturn(Mono.just(jwtWithoutShopOrRole()));

        assertThat(check("/api/staff/access").block().isGranted()).isFalse();
    }

    private Mono<org.springframework.security.authorization.AuthorizationDecision> check(String path) {
        return manager.check(
                Mono.just(authentication()),
                new AuthorizationContext(MockServerWebExchange.from(MockServerHttpRequest.get(path).build())));
    }

    private static OAuth2AuthenticationToken authentication() {
        DefaultOAuth2User principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("sub", "user-1", "preferred_username", "shop-user"),
                "sub");
        return new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "keycloak");
    }

    private static OAuth2AuthorizedClient client(String tokenValue) {
        ClientRegistration registration = ClientRegistration.withRegistrationId("keycloak")
                .clientId("chemist-shop-ui")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://127.0.0.1:5173/login/oauth2/code/keycloak")
                .authorizationUri("http://127.0.0.1:8081/auth")
                .tokenUri("http://127.0.0.1:8081/token")
                .userInfoUri("http://127.0.0.1:8081/userinfo")
                .userNameAttributeName("sub")
                .clientName("Keycloak")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(
                TokenType.BEARER, tokenValue, Instant.now().minusSeconds(1), Instant.now().plusSeconds(5));
        return new OAuth2AuthorizedClient(registration, "user-1", token);
    }

    private static Jwt jwt(String tokenValue, String role) {
        return Jwt.withTokenValue(tokenValue)
                .header("alg", "RS256")
                .claim("iss", "http://127.0.0.1:8081/realms/chemist-shop")
                .claim("sub", "user-1")
                .claim("preferred_username", "shop-user")
                .claim("shop_id", "shop-17")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .issuedAt(Instant.now().minusSeconds(1))
                .expiresAt(Instant.now().plusSeconds(5))
                .build();
    }

    private static Jwt jwtWithoutShopOrRole() {
        return Jwt.withTokenValue("invalid-token")
                .header("alg", "RS256")
                .claim("iss", "http://127.0.0.1:8081/realms/chemist-shop")
                .claim("sub", "user-1")
                .claim("preferred_username", "shop-user")
                .claim("realm_access", Map.of("roles", List.of()))
                .issuedAt(Instant.now().minusSeconds(1))
                .expiresAt(Instant.now().plusSeconds(5))
                .build();
    }
}
