package com.chemistshop.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import reactor.core.publisher.Mono;

class BackupArchiveServiceTest {

    @TempDir
    Path backupDirectory;

    private ShopDataBackupService backupService;
    private BackupArchiveService archiveService;

    @BeforeEach
    void setUp() {
        backupService = mock(ShopDataBackupService.class);
        when(backupService.createBackup("shop-17")).thenReturn(Mono.just("backup-data".getBytes()));
        archiveService = new BackupArchiveService(backupService, "shop-17", backupDirectory.toString());
    }

    @Test
    void dailyArchivesAreWrittenAndOnlyTheFourteenNewestAreKept() throws Exception {
        for (int index = 0; index < 15; index++) {
            assertThat(archiveService.createDailyBackup().block().successful()).isTrue();
        }

        try (var files = Files.list(backupDirectory)) {
            assertThat(files.filter(path -> path.getFileName().toString().startsWith("chemist-shop-daily-")))
                    .hasSize(14);
        }
        assertThat(archiveService.latestRun().type()).isEqualTo("DAILY");
        assertThat(archiveService.latestRun().successful()).isTrue();
    }

    @Test
    void weeklyArchivesHaveIndependentEightCopyRetention() throws Exception {
        for (int index = 0; index < 9; index++) {
            assertThat(archiveService.createWeeklyBackup().block().successful()).isTrue();
        }

        try (var files = Files.list(backupDirectory)) {
            assertThat(files.filter(path -> path.getFileName().toString().startsWith("chemist-shop-weekly-")))
                    .hasSize(8);
        }
    }

    @Test
    void missingExternalDriveFailsAndIsReportedWithoutFallback() {
        BackupArchiveService unconfigured = new BackupArchiveService(backupService, "shop-17", "");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> unconfigured.createDailyBackup().block())
                .hasMessageContaining("second drive or USB drive");

        assertThat(unconfigured.latestRun().successful()).isFalse();
        assertThat(unconfigured.latestRun().message()).contains("Backup failed");
    }
}
