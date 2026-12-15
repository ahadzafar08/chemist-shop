package com.chemistshop.data;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
public class BackupArchiveService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BackupArchiveService.class);
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final int DAILY_RETENTION = 14;
    private static final int WEEKLY_RETENTION = 8;

    private final ShopDataBackupService backupService;
    private final String shopId;
    private final String directory;
    private final AtomicReference<BackupRunStatus> latestRun =
            new AtomicReference<>(new BackupRunStatus("NOT_RUN", null, false, "No scheduled backup has run yet."));

    public BackupArchiveService(
            ShopDataBackupService backupService,
            @Value("${chemist-shop.security.shop-id}") String shopId,
            @Value("${chemist-shop.backup.directory:}") String directory) {
        this.backupService = backupService;
        this.shopId = shopId;
        this.directory = directory;
    }

    public Mono<BackupRunStatus> createDailyBackup() {
        return createBackup("daily", DAILY_RETENTION);
    }

    public Mono<BackupRunStatus> createWeeklyBackup() {
        return createBackup("weekly", WEEKLY_RETENTION);
    }

    public BackupRunStatus latestRun() {
        return latestRun.get();
    }

    private Mono<BackupRunStatus> createBackup(String type, int retention) {
        return backupService.createBackup(shopId)
                .flatMap(bytes -> Mono.fromCallable(() -> writeArchive(type, retention, bytes))
                        .subscribeOn(Schedulers.boundedElastic()))
                .map(path -> {
                    BackupRunStatus status = new BackupRunStatus(
                            type.toUpperCase(), Instant.now(), true, "Backup completed.");
                    latestRun.set(status);
                    LOGGER.info("{} shop backup saved to {}", type, path);
                    return status;
                })
                .doOnError(error -> {
                    BackupRunStatus status = new BackupRunStatus(
                            type.toUpperCase(), Instant.now(), false, "Backup failed: " + error.getMessage());
                    latestRun.set(status);
                    LOGGER.error("{} shop backup failed; no local-disk fallback was used", type, error);
                });
    }

    private Path writeArchive(String type, int retention, byte[] bytes) throws IOException {
        if (directory.isBlank()) {
            throw new IOException("CHEMIST_BACKUP_HOST_PATH must point to a second drive or USB drive.");
        }

        Path backupDirectory = Path.of(directory).toAbsolutePath().normalize();
        Files.createDirectories(backupDirectory);
        if (!Files.isDirectory(backupDirectory) || !Files.isWritable(backupDirectory)) {
            throw new IOException("The configured external backup location is not writable.");
        }

        String timestamp = LocalDateTime.now().format(FILE_TIMESTAMP) + "-" + UUID.randomUUID().toString().substring(0, 8);
        String prefix = "chemist-shop-" + type + "-";
        Path temporaryFile = Files.createTempFile(backupDirectory, prefix, ".tmp");
        try {
            Files.write(temporaryFile, bytes);
            Path archive = backupDirectory.resolve(prefix + timestamp + ".json");
            try {
                Files.move(temporaryFile, archive, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporaryFile, archive);
            }
            pruneOldArchives(backupDirectory, prefix, retention);
            return archive;
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private static void pruneOldArchives(Path directory, String prefix, int retention) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            Path[] archives = files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().startsWith(prefix)
                            && path.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), Comparator.reverseOrder()))
                    .toArray(Path[]::new);
            for (int index = retention; index < archives.length; index++) {
                Files.delete(archives[index]);
            }
        }
    }

    public record BackupRunStatus(String type, Instant completedAt, boolean successful, String message) {
    }
}
