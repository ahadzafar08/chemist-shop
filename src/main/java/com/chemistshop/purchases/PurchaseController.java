package com.chemistshop.purchases;

import java.util.UUID;

import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/owner/purchases")
public class PurchaseController {

    private final PurchaseService service;

    public PurchaseController(PurchaseService service) {
        this.service = service;
    }

    @GetMapping
    public Flux<PurchaseView> list(ServerWebExchange exchange) {
        return service.list(verifiedUser(exchange).shopId());
    }

    @GetMapping("/{id}")
    public Mono<PurchaseView> get(@PathVariable UUID id, ServerWebExchange exchange) {
        return service.get(verifiedUser(exchange).shopId(), id);
    }

    @PostMapping
    public Mono<ResponseEntity<PurchaseView>> create(
            @Valid @RequestBody PurchaseInput input,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return service.create(user.shopId(), user.username(), input)
                .map(purchase -> ResponseEntity.status(HttpStatus.CREATED).body(purchase));
    }

    @PostMapping("/{id}/confirm")
    public Mono<PurchaseView> confirm(@PathVariable UUID id, ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return service.confirm(user.shopId(), id, user.username());
    }

    private static AuthenticatedShopUser verifiedUser(ServerWebExchange exchange) {
        AuthenticatedShopUser user =
                exchange.getAttribute(LiveIdentityAuthorizationManager.VERIFIED_USER_ATTRIBUTE);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return user;
    }
}
