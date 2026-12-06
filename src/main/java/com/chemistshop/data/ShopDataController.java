package com.chemistshop.data;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/owner/data")
public class ShopDataController {

    private static final String CSV_TEMPLATE = String.join(",",
            CsvImportParser.HEADERS) + "\r\n";

    private final ShopDataBackupService backupService;
    private final CsvImportService importService;

    public ShopDataController(ShopDataBackupService backupService, CsvImportService importService) {
        this.backupService = backupService;
        this.importService = importService;
    }

    @GetMapping("/backup")
    public Mono<ResponseEntity<byte[]>> downloadBackup(ServerWebExchange exchange) {
        String shopId = verifiedUser(exchange).shopId();
        String filename = "chemist-shop-backup-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json";
        return backupService.createBackup(shopId)
                .map(bytes -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.CONTENT_DISPOSITION,
                                ContentDisposition.attachment().filename(filename).build().toString())
                        .body(bytes));
    }

    @PostMapping(path = "/backup/restore", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<Void>> restoreBackup(
            @RequestBody BackupDocument backup,
            ServerWebExchange exchange) {
        return backupService.restoreBackup(verifiedUser(exchange).shopId(), backup)
                .thenReturn(ResponseEntity.noContent().build());
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> downloadImportTemplate() {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("chemist-shop-import-template.csv").build().toString())
                .body(CSV_TEMPLATE.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping(path = "/import", consumes = "text/csv")
    public Mono<ResponseEntity<ImportResult>> importCsv(
            @RequestBody byte[] csv,
            ServerWebExchange exchange) {
        AuthenticatedShopUser user = verifiedUser(exchange);
        return importService.importCsv(user.shopId(), user.username(), csv)
                .map(result -> ResponseEntity.status(result.imported()
                                ? 200
                                : 400)
                        .body(result));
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
