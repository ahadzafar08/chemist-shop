package com.chemistshop.security;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.server.DefaultServerOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.client.oidc.web.server.logout.OidcClientInitiatedServerLogoutSuccessHandler;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.csrf.WebSessionServerCsrfTokenRepository;
import org.springframework.security.web.server.authorization.HttpStatusServerAccessDeniedHandler;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationEntryPoint;
import org.springframework.web.server.session.CookieWebSessionIdResolver;
import org.springframework.web.server.session.WebSessionIdResolver;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfiguration {

    @Bean
    ReactiveClientRegistrationRepository clientRegistrationRepository(
            @Value("${chemist-shop.security.issuer-uri}") String issuerUri,
            @Value("${APP_PUBLIC_BASE_URL:http://127.0.0.1:5173}") String publicBaseUrl,
    @Value("${chemist-shop.security.backchannel-issuer-uri}") String backchannelIssuerUri)
    {
        ClientRegistration keycloak = ClientRegistration.withRegistrationId("keycloak")
                .clientId("chemist-shop-ui")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(publicBaseUrl + "/login/oauth2/code/{registrationId}")
                .scope(OidcScopes.OPENID, OidcScopes.PROFILE)
                .authorizationUri(issuerUri + "/protocol/openid-connect/auth")
                //.tokenUri(issuerUri + "/protocol/openid-connect/token")
                //.userInfoUri(issuerUri + "/protocol/openid-connect/userinfo")
                .tokenUri(backchannelIssuerUri + "/protocol/openid-connect/token")
                .userInfoUri(backchannelIssuerUri+ "/protocol/openid-connect/userinfo")
                .userNameAttributeName("sub")
                //.jwkSetUri(issuerUri + "/protocol/openid-connect/certs")
                .jwkSetUri(backchannelIssuerUri + "/protocol/openid-connect/certs")
                .issuerUri(issuerUri)
                .providerConfigurationMetadata(java.util.Map.of(
                        "end_session_endpoint", issuerUri + "/protocol/openid-connect/logout"))
                .clientName("Keycloak")
                .build();
        return new InMemoryReactiveClientRegistrationRepository(keycloak);
    }

    @Bean
    ReactiveJwtDecoder reactiveJwtDecoder(
            @Value("${chemist-shop.security.issuer-uri}") String issuerUri,
            @Value("${chemist-shop.security.backchannel-issuer-uri}") String backchannelIssuerUri) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                        //.withJwkSetUri(issuerUri + "/protocol/openid-connect/certs")
                .withJwkSetUri(backchannelIssuerUri + "/protocol/openid-connect/certs")
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuerUri));
        return decoder;
    }

    @Bean
    ReactiveOAuth2AuthorizedClientManager authorizedClientManager(
            ReactiveClientRegistrationRepository registrations,
            ServerOAuth2AuthorizedClientRepository authorizedClients) {
        DefaultReactiveOAuth2AuthorizedClientManager manager =
                new DefaultReactiveOAuth2AuthorizedClientManager(registrations, authorizedClients);
        manager.setAuthorizedClientProvider(ReactiveOAuth2AuthorizedClientProviderBuilder.builder()
                .authorizationCode()
                .refreshToken(refreshToken -> refreshToken.clockSkew(Duration.ZERO))
                .build());
        return manager;
    }

    @Bean
    LiveIdentityAuthorizationManager liveIdentityAuthorizationManager(
            ReactiveOAuth2AuthorizedClientManager authorizedClientManager,
            ReactiveJwtDecoder jwtDecoder,
            @Value("${chemist-shop.security.shop-id}") String shopId) {
        return new LiveIdentityAuthorizationManager(authorizedClientManager, jwtDecoder, shopId);
    }

    @Bean
    WebSessionIdResolver webSessionIdResolver(
            @Value("${chemist-shop.security.cookie-secure:false}") boolean secureCookie) {
        CookieWebSessionIdResolver resolver = new CookieWebSessionIdResolver();
        resolver.setCookieName("CHEMIST_SESSION");
        resolver.addCookieInitializer(cookie -> cookie
                .httpOnly(true)
                .sameSite("Lax")
                .secure(secureCookie)
                .path("/"));
        return resolver;
    }

    @Bean
    SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http,
            ReactiveClientRegistrationRepository registrations,
            LiveIdentityAuthorizationManager liveIdentityAuthorizationManager,
            @Value("${APP_PUBLIC_BASE_URL:http://127.0.0.1:5173}") String publicBaseUrl) {
        DefaultServerOAuth2AuthorizationRequestResolver requestResolver =
                new DefaultServerOAuth2AuthorizationRequestResolver(registrations);
        requestResolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());

        OidcClientInitiatedServerLogoutSuccessHandler logoutHandler =
                new OidcClientInitiatedServerLogoutSuccessHandler(registrations);
        logoutHandler.setPostLogoutRedirectUri(publicBaseUrl + "/");

        return http
                .csrf(csrf -> csrf.csrfTokenRepository(new WebSessionServerCsrfTokenRepository()))
                .authorizeExchange(authorize -> authorize
                        .pathMatchers("/api/health", "/api/csrf").permitAll()
                        .pathMatchers("/api/**").access(liveIdentityAuthorizationManager)
                        .anyExchange().permitAll())
                .oauth2Login(oauth2 -> oauth2
                        .authorizationRequestResolver(requestResolver))
                .oauth2Client(Customizer.withDefaults())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessHandler(logoutHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((exchange, exception) -> {
                            if (exchange.getRequest().getPath().value().startsWith("/api/")) {
                                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                                return exchange.getResponse().setComplete();
                            }
                            return new RedirectServerAuthenticationEntryPoint(
                                    publicBaseUrl + "/oauth2/authorization/keycloak")
                                    .commence(exchange, exception);
                        })
                        .accessDeniedHandler(new HttpStatusServerAccessDeniedHandler(HttpStatus.FORBIDDEN)))
                .build();
    }
}
