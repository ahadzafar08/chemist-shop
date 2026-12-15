package com.chemistshop.reports;

import java.time.LocalDate;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.scheduler.Schedulers;

@Component
public class DailySalesEmailJob {

    private static final Logger LOGGER = LoggerFactory.getLogger(DailySalesEmailJob.class);

    private final ShopReportsService reportsService;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String shopId;
    private final String recipient;
    private final String sender;
    private final String smtpHost;
    private final ZoneId timeZone;

    public DailySalesEmailJob(
            ShopReportsService reportsService,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${chemist-shop.security.shop-id}") String shopId,
            @Value("${chemist-shop.email.owner-address:}") String recipient,
            @Value("${chemist-shop.email.from-address:}") String sender,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${chemist-shop.backup.time-zone:Asia/Kolkata}") String timeZone) {
        this.reportsService = reportsService;
        this.mailSenderProvider = mailSenderProvider;
        this.shopId = shopId;
        this.recipient = recipient;
        this.sender = sender;
        this.smtpHost = smtpHost;
        this.timeZone = ZoneId.of(timeZone);
    }

    // @Scheduled(cron = "0 05 23 * * *",
    @Scheduled(cron = "${chemist-shop.schedule.backup-cron:0 50 22 * * *}",
            zone = "${chemist-shop.backup.time-zone:Asia/Kolkata}")
    @Scheduled(cron = "${chemist-shop.schedule.report-email-cron:0 55 22 * * *}",
            zone = "${chemist-shop.backup.time-zone:Asia/Kolkata}")
    @Scheduled(cron = "${chemist-shop.schedule.third-job-cron:0 5 23 * * *}",
            zone = "${chemist-shop.backup.time-zone:Asia/Kolkata}")

    public void sendDailyNetSales() {
        if (recipient.isBlank() || sender.isBlank() || smtpHost.isBlank()) {
            LOGGER.warn("Daily sales email skipped: configure the owner email and SMTP settings.");
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            LOGGER.error("Daily sales email skipped: SMTP is not configured; billing remains available.");
            return;
        }

        LocalDate reportDate = LocalDate.now(timeZone);
        reportsService.dailySummary(shopId, reportDate)
                .publishOn(Schedulers.boundedElastic())
                .doOnNext(summary -> {
                    SimpleMailMessage message = new SimpleMailMessage();
                    message.setFrom(sender);
                    message.setTo(recipient);
                    message.setSubject("Chemist Shop daily net sales");
                    message.setText("Net sales for " + summary.date() + ": " + summary.netSales());
                    mailSender.send(message);
                    LOGGER.info("Daily net-sales email sent for {}", summary.date());
                })
                .subscribe(
                        ignored -> { },
                        error -> LOGGER.error(
                                "Daily net-sales email failed; shop billing was not affected", error));
    }
}
