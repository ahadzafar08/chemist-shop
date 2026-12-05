package com.chemistshop.security;

import java.util.Map;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.ReactiveAuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LiveIdentityAuthorizationManager implements ReactiveAuthorizationManager<AuthorizationContext> {

    private static final Logger LOGGER = LoggerFactory.getLogger(LiveIdentityAuthorizationManager.class);
    public static final String VERIFIED_USER_ATTRIBUTE = AuthenticatedShopUser.class.getName();

    private final ReactiveOAuth2AuthorizedClientManager authorizedClientManager;
    private final ReactiveJwtDecoder jwtDecoder;
    private final String configuredShopId;

    public LiveIdentityAuthorizationManager(
            ReactiveOAuth2AuthorizedClientManager authorizedClientManager,
            ReactiveJwtDecoder jwtDecoder,
            String configuredShopId) {
        this.authorizedClientManager = authorizedClientManager;
        this.jwtDecoder = jwtDecoder;
        this.configuredShopId = configuredShopId;
    }

    @Override
    public Mono<AuthorizationDecision> check(Mono<Authentication> authentication, AuthorizationContext context) {
        return authentication
                .filter(Authentication::isAuthenticated)
                .filter(OAuth2AuthenticationToken.class::isInstance)
                .cast(OAuth2AuthenticationToken.class)
                .flatMap(auth -> authorize(auth, context.getExchange()))
                .defaultIfEmpty(new AuthorizationDecision(false));
    }

    private Mono<AuthorizationDecision> authorize(OAuth2AuthenticationToken authentication, ServerWebExchange exchange) {
        OAuth2AuthorizeRequest request = OAuth2AuthorizeRequest
                .withClientRegistrationId(authentication.getAuthorizedClientRegistrationId())
                .principal(authentication)
                .attribute(ServerWebExchange.class.getName(), exchange)
                .build();

        return authorizedClientManager.authorize(request)
                .flatMap(client -> jwtDecoder.decode(client.getAccessToken().getTokenValue())
                        .map(jwt -> {
                            Map<String, Object> claims = jwt.getClaims();
                            AuthenticatedShopUser user =
                                    AuthenticatedShopUser.fromClaims(claims, configuredShopId);
                            if (user == null || !user.subject().equals(authentication.getName())) {
                                return new AuthorizationDecision(false);
                            }

                            exchange.getAttributes().put(VERIFIED_USER_ATTRIBUTE, user);
                            return new AuthorizationDecision(isAllowedForPath(user, exchange));
                        }))
                .doOnError(error -> LOGGER.warn("Current identity verification failed; denying access", error))
                .onErrorReturn(new AuthorizationDecision(false))
                .defaultIfEmpty(new AuthorizationDecision(false));
    }

    private static boolean isAllowedForPath(AuthenticatedShopUser user, ServerWebExchange exchange) {
        String path = exchange.getRequest().getPath().value();
        if (path.startsWith("/api/owner/")) {
            return user.roles().contains(ShopRole.OWNER);
        }
        if (path.startsWith("/api/staff/")) {
            return user.roles().contains(ShopRole.OWNER) || user.roles().contains(ShopRole.STAFF);
        }
        return path.equals("/api/me");
    }
}
