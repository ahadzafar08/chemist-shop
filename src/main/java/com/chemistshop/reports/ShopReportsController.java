package com.chemistshop.reports;

import java.time.LocalDate;

import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/owner/reports")
public class ShopReportsController {

    private final ShopReportsService reportsService;

    public ShopReportsController(ShopReportsService reportsService) {
        this.reportsService = reportsService;
    }

    @GetMapping("/daily-summary")
    public Mono<ShopReportsService.SalesSummary> dailySummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            ServerWebExchange exchange) {
        return reportsService.dailySummary(verifiedUser(exchange).shopId(), date);
    }

    @GetMapping("/sales-by-item")
    public Flux<ShopReportsService.SalesByItem> salesByItem(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            ServerWebExchange exchange) {
        return reportsService.salesByItem(verifiedUser(exchange).shopId(), date);
    }

    @GetMapping("/low-stock")
    public Flux<ShopReportsService.LowStockItem> lowStock(ServerWebExchange exchange) {
        return reportsService.lowStock(verifiedUser(exchange).shopId());
    }

    @GetMapping("/returns")
    public Flux<ShopReportsService.ReturnedItem> returns(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            ServerWebExchange exchange) {
        return reportsService.returns(verifiedUser(exchange).shopId(), date);
    }

    @GetMapping("/monthly-totals")
    public Mono<ShopReportsService.SalesSummary> monthlyTotals(
            @RequestParam int year,
            @RequestParam int month,
            ServerWebExchange exchange) {
        if (year < 1 || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The requested month is invalid.");
        }
        return reportsService.monthlyTotals(verifiedUser(exchange).shopId(), year, month);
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
