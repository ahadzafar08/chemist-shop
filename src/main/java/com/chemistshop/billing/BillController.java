package com.chemistshop.billing;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api/staff/bills")
public class BillController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BillController.class);
    private final BillingService service;

    public BillController(BillingService service) {
        this.service = service;
    }

    @GetMapping
    public Flux<BillView> list(ServerWebExchange exchange) {
        return service.list(verifiedUser(exchange).shopId());
    }

    @GetMapping("/{id}")
    public Mono<BillView> get(@PathVariable UUID id, ServerWebExchange exchange) {
        return service.get(verifiedUser(exchange).shopId(), id);
    }

    @PostMapping
    public Mono<ResponseEntity<BillView>> createDraft(
            @Valid @RequestBody BillInput input,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return service.createDraft(user.shopId(), user.username(), input)
                .map(bill -> ResponseEntity.status(HttpStatus.CREATED).body(bill));
    }

    @PostMapping("/{id}/confirm")
    public Mono<BillView> confirm(
            @PathVariable UUID id,
            @Valid @RequestBody ConfirmBillInput input,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return service.confirm(user.shopId(), id, user.username(), input.paymentMethod())
                .doOnNext(view -> LOGGER.info("Bill confirmed: number={}, amount={}",
                        view.bill().billNumber(),
                        view.bill().total().toPlainString()));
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
