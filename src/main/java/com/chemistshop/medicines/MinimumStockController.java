package com.chemistshop.medicines;

import java.util.UUID;

import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/owner/medicines")
public class MinimumStockController {

    private final MedicineService service;

    public MinimumStockController(MedicineService service) {
        this.service = service;
    }

    @PatchMapping("/{id}/minimum-stock")
    public Mono<Medicine> setMinimumStock(
            @PathVariable UUID id,
            @Valid @RequestBody MinimumStockInput input,
            ServerWebExchange exchange) {
        return service.setMinimumStockQuantity(verifiedUser(exchange).shopId(), id,
                input.minimumStockQuantity());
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
