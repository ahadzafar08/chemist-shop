package com.chemistshop.data;

import com.chemistshop.security.AuthenticatedShopUser;
import com.chemistshop.security.LiveIdentityAuthorizationManager;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;

@RestController
@RequestMapping("/api/owner/data/backups")
public class BackupStatusController {

    private final BackupArchiveService backupArchiveService;

    public BackupStatusController(BackupArchiveService backupArchiveService) {
        this.backupArchiveService = backupArchiveService;
    }

    @GetMapping("/status")
    public BackupArchiveService.BackupRunStatus status(ServerWebExchange exchange) {
        verifiedUser(exchange);
        return backupArchiveService.latestRun();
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
