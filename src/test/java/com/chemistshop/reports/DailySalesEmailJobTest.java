package com.chemistshop.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;

class DailySalesEmailJobTest {

    @Test
    void sendsOnlyTheDateAndNetSalesTotalToTheConfiguredOwner() {
        ShopReportsService reports = mock(ShopReportsService.class);
        ObjectProvider<JavaMailSender> senderProvider = mock(ObjectProvider.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        LocalDate reportDate = LocalDate.now();
        when(senderProvider.getIfAvailable()).thenReturn(sender);
        when(reports.dailySummary("shop-17", reportDate)).thenReturn(Mono.just(
                new ShopReportsService.SalesSummary(
                        reportDate, 4, new BigDecimal("1250.00"),
                        new BigDecimal("50.00"), new BigDecimal("1200.00"))));

        DailySalesEmailJob job = new DailySalesEmailJob(
                reports, senderProvider, "shop-17", "owner@example.test", "shop@example.test",
                "smtp.example.test", "UTC");
        job.sendDailyNetSales();

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, timeout(2000)).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly("owner@example.test");
        assertThat(message.getValue().getFrom()).isEqualTo("shop@example.test");
        assertThat(message.getValue().getSubject()).isEqualTo("Chemist Shop daily net sales");
        assertThat(message.getValue().getText())
                .isEqualTo("Net sales for " + reportDate + ": 1200.00");
    }

    @Test
    void skipsEmailWhenSmtpIsNotConfigured() {
        ShopReportsService reports = mock(ShopReportsService.class);
        ObjectProvider<JavaMailSender> senderProvider = mock(ObjectProvider.class);

        DailySalesEmailJob job = new DailySalesEmailJob(
                reports, senderProvider, "shop-17", "owner@example.test", "shop@example.test", "", "UTC");
        job.sendDailyNetSales();

        org.mockito.Mockito.verifyNoInteractions(senderProvider, reports);
    }
}
