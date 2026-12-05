package com.chemistshop.api;

import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import com.chemistshop.security.ShopRole;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api")
public class AuthenticationController {

    @GetMapping("/csrf")
    public Mono<CsrfView> csrf(ServerWebExchange exchange) {
        Mono<CsrfToken> csrfToken = exchange.getAttribute(CsrfToken.class.getName());
        return csrfToken.map(token -> new CsrfView(token.getToken()));
    }

    @GetMapping("/me")
    public Mono<UserView> currentUser(ServerWebExchange exchange) {
        AuthenticatedShopUser user =
                exchange.getAttribute(LiveIdentityAuthorizationManager.VERIFIED_USER_ATTRIBUTE);
        if (user == null) {
            return Mono.error(new IllegalStateException("Authenticated user was not verified"));
        }
        ShopRole role = user.roles().iterator().next();
        return Mono.just(new UserView(user.username(), role.name()));
    }

    @GetMapping("/owner/access")
    public Mono<AccessView> ownerAccess() {
        return Mono.just(new AccessView("OWNER"));
    }

    @GetMapping("/staff/access")
    public Mono<AccessView> staffAccess() {
        return Mono.just(new AccessView("STAFF"));
    }

    public record CsrfView(String token) {
    }

    public record UserView(String username, String role) {
    }

    public record AccessView(String area) {
    }
}
