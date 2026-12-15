package com.chemistshop.api;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatusException(
            ResponseStatusException exception,
            ServerWebExchange exchange) {
        HttpStatusCode status = exception.getStatusCode();
        String detail = status.is4xxClientError() && hasText(exception.getReason())
                ? exception.getReason()
                : defaultDetail(status);

        if (status.is5xxServerError()) {
            LOGGER.error("API request failed with status {} requestId={}",
                    status.value(), exchange.getRequest().getId(), exception);
        }

        return problem(status, detail, exchange);
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ProblemDetail> handleInvalidInput(ServerWebInputException exception,
            ServerWebExchange exchange) {
        return problem(HttpStatus.BAD_REQUEST, "The request body or parameters are invalid.", exchange);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpectedException(
            Exception exception,
            ServerWebExchange exchange) {
        LOGGER.error("Unhandled API error requestId={}", exchange.getRequest().getId(), exception);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred. Please try again.", exchange);
    }

    private static ResponseEntity<ProblemDetail> problem(
            HttpStatusCode status,
            String detail,
            ServerWebExchange exchange) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setType(URI.create("about:blank"));
        body.setTitle(title(status));
        body.setInstance(URI.create(exchange.getRequest().getPath().value()));
        body.setProperty("code", "http." + status.value());
        body.setProperty("requestId", exchange.getRequest().getId());

        return ResponseEntity.status(status)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(body);
    }

    private static String defaultDetail(HttpStatusCode status) {
        if (status.value() == HttpStatus.NOT_FOUND.value()) {
            return "The requested resource was not found.";
        }
        if (status.value() == HttpStatus.UNAUTHORIZED.value()) {
            return "Authentication is required.";
        }
        if (status.value() == HttpStatus.FORBIDDEN.value()) {
            return "You do not have permission to perform this action.";
        }
        if (status.value() == HttpStatus.CONFLICT.value()) {
            return "The request conflicts with the current resource state.";
        }
        return status.is4xxClientError()
                ? "The request could not be completed."
                : "An unexpected error occurred. Please try again.";
    }

    private static String title(HttpStatusCode status) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        return knownStatus == null ? "Request failed" : knownStatus.getReasonPhrase();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
