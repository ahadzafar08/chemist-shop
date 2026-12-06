package com.chemistshop.medicines;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/staff/medicines")
public class MedicineController {

    private final MedicineService service;

    public MedicineController(MedicineService service) {
        this.service = service;
    }

    @GetMapping
    public Flux<Medicine> search(
            @RequestParam(defaultValue = "") String query,
            ServerWebExchange exchange) {
        if (query.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search text is too long");
        }
        return service.search(verifiedUser(exchange).shopId(), query);
    }

    @PostMapping
    public Mono<ResponseEntity<Medicine>> create(
            @Valid @RequestBody MedicineInput input,
            ServerWebExchange exchange) {
        return service.create(verifiedUser(exchange).shopId(), input)
                .map(medicine -> ResponseEntity.status(HttpStatus.CREATED).body(medicine));
    }

    @PutMapping("/{id}")
    public Mono<Medicine> update(
            @PathVariable UUID id,
            @Valid @RequestBody MedicineInput input,
            ServerWebExchange exchange) {
        return service.update(verifiedUser(exchange).shopId(), id, input);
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
