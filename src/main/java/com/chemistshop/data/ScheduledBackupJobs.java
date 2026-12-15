package com.chemistshop.data;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ScheduledBackupJobs {

    private static final Logger LOGGER = LoggerFactory.getLogger(ScheduledBackupJobs.class);

    private final BackupArchiveService backupArchiveService;

    public ScheduledBackupJobs(BackupArchiveService backupArchiveService) {
        this.backupArchiveService = backupArchiveService;
    }

    @Scheduled(cron = "0 5 23 * * *", zone = "${chemist-shop.backup.time-zone:Asia/Kolkata}")
    public void dailyBackup() {
        backupArchiveService.createDailyBackup()
                .subscribe(status -> LOGGER.info("Daily backup status: {}", status.message()),
                        error -> LOGGER.error("Daily backup could not be completed", error));
    }

    @Scheduled(cron = "0 10 23 * * SUN", zone = "${chemist-shop.backup.time-zone:Asia/Kolkata}")
    public void weeklyBackup() {
        backupArchiveService.createWeeklyBackup()
                .subscribe(status -> LOGGER.info("Weekly backup status: {}", status.message()),
                        error -> LOGGER.error("Weekly backup could not be completed", error));
    }
}
