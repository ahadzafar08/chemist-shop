package com.chemistshop.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;
import com.chemistshop.security.SecurityConfiguration;

@WebFluxTest({HealthController.class, AuthenticationController.class})
@Import(SecurityConfiguration.class)
class HealthControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void healthEndpointReturnsUpStatus() {
        webTestClient.get()
                .uri("/api/health")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void protectedApiRequiresAuthentication() {
        webTestClient.get()
                .uri("/api/me")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void csrfEndpointReturnsTokenAndLogoutRejectsMissingToken() {
        webTestClient.get()
                .uri("/api/csrf")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueMatches("Set-Cookie", ".*HttpOnly.*SameSite=Lax.*")
                .expectBody()
                .jsonPath("$.token").isNotEmpty();

        webTestClient.post()
                .uri("/logout")
                .exchange()
                .expectStatus().isForbidden();

    }
}
