package com.chemistshop.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void returnsSafeBusinessDetailAndRequestCorrelationForClientErrors() {
        var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/staff/bills/123/returns").build());

        var response = handler.handleResponseStatusException(
                new ResponseStatusException(
                        HttpStatus.CONFLICT, "Only complete packs originally sold as packs can be returned."),
                exchange);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getHeaders().getContentType().toString()).isEqualTo("application/problem+json");
        ProblemDetail body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getTitle()).isEqualTo("Conflict");
        assertThat(body.getStatus()).isEqualTo(409);
        assertThat(body.getDetail()).isEqualTo(
                "Only complete packs originally sold as packs can be returned.");
        assertThat(body.getInstance().toString()).isEqualTo("/api/staff/bills/123/returns");
        assertThat(body.getProperties()).containsEntry("code", "http.409");
        assertThat(body.getProperties().get("requestId")).isNotNull();
    }

    @Test
    void hidesInternalExceptionDetailsFromClients() {
        var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/staff/bills").build());

        var response = handler.handleResponseStatusException(
                new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "database credentials"),
                exchange);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDetail())
                .isEqualTo("An unexpected error occurred. Please try again.");
    }
}
