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
@RequestMapping("/api/owner/batches")
public class StockManagementController {

    private final StockManagementService service;

    public StockManagementController(StockManagementService service) {
        this.service = service;
    }

    @PostMapping("/{id}/adjustments")
    public Mono<ResponseEntity<StockAdjustment>> adjust(
            @PathVariable UUID id,
            @Valid @RequestBody StockAdjustmentInput input,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return service.adjust(user.shopId(), id, user.username(), input)
                .map(adjustment -> ResponseEntity.status(HttpStatus.CREATED).body(adjustment));
    }

    @GetMapping("/{id}/adjustments")
    public Flux<StockAdjustment> history(@PathVariable UUID id, ServerWebExchange exchange) {
        return service.history(verifiedUser(exchange).shopId(), id);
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
