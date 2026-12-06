package com.chemistshop.billing;

import java.util.UUID;

import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import com.chemistshop.security.ShopRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api")
public class BillReturnsController {

    private final BillReturnsService service;

    public BillReturnsController(BillReturnsService service) {
        this.service = service;
    }

    @PostMapping("/staff/bills/{id}/returns")
    public Mono<BillReturnView> returnPacks(
            @PathVariable UUID id,
            @Valid @RequestBody BillReturnInput input,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return service.returnPacks(user.shopId(), id, user.username(), input);
    }

    @PostMapping("/owner/bills/{id}/cancel")
    public Mono<BillView> cancel(
            @PathVariable UUID id,
            @Valid @RequestBody CancelBillInput input,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        if (!user.roles().contains(ShopRole.OWNER)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return service.cancel(user.shopId(), id, user.username(), input.reason().trim());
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
