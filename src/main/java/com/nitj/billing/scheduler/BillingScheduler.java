package com.nitj.billing.scheduler;

import com.nitj.billing.config.KafkaTopicConfig;
import com.nitj.billing.enums.AgingBucket;
import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.enums.SubscriptionStatus;
import com.nitj.billing.event.InvoiceOverdueEvent;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.model.InvoiceLineItem;
import com.nitj.billing.model.Subscription;
import com.nitj.billing.repository.InvoiceRepository;
import com.nitj.billing.repository.SubscriptionRepository;
import com.nitj.billing.service.InvoiceService;
import com.nitj.billing.service.UsageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class BillingScheduler {

    @Autowired
    private SubscriptionRepository subscriptionRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private com.nitj.billing.service.BillingService billingService;

    @Autowired
    private KafkaTemplate<String, InvoiceOverdueEvent> kafkaTemplate;

    @Scheduled(cron = "0 0 0 * * ?")
    @Scheduled(cron = "0 0 0 * * ?")
    public void processDailySubscriptionBilling() {
        System.out.println("[CRON WORKER] Running automated billing cycle...");
        LocalDateTime now = LocalDateTime.now();
        for (Long id : subscriptionRepository.findDueIds(SubscriptionStatus.ACTIVE, now)) {
            try {
                if (billingService.billSubscription(id, now)) {
                    System.out.println("[CRON WORKER] Successfully processed contract ID: " + id);
                }
            } catch (Exception e) {
                System.err.println("[CRON WORKER ERROR] Sub ID: " + id + " - " + e.getMessage());
            }
        }
    }

    @Scheduled(cron = "0 30 0 * * ?")
    @Transactional(readOnly = true)
    public void processOverdueAgingBuckets() {
        System.out.println("[AGING WORKER] Scanning for overdue invoices...");
        List<Invoice> allInvoices = invoiceRepository.findAll();
        LocalDateTime now = LocalDateTime.now();

        for (Invoice invoice : allInvoices) {
            if (invoice.getStatus() == InvoiceStatus.PENDING &&
                    invoice.getDueDate() != null &&
                    invoice.getDueDate().isBefore(now)) {

                long daysOverdue = ChronoUnit.DAYS.between(invoice.getDueDate(), now);
                AgingBucket bucket;
                if (daysOverdue <= 30) {
                    bucket = AgingBucket.BUCKET_30;
                } else if (daysOverdue <= 60) {
                    bucket = AgingBucket.BUCKET_60;
                } else {
                    bucket = AgingBucket.BUCKET_90_PLUS;
                }
                InvoiceOverdueEvent overdueEvent = new InvoiceOverdueEvent(
                        invoice.getId(),
                        invoice.getTenant().getId(),
                        invoice.getCustomer().getEmail(),
                        invoice.getTotalAmount(),
                        daysOverdue,
                        bucket
                );
                kafkaTemplate.send(
                        KafkaTopicConfig.OVERDUE_INVOICES,
                        String.valueOf(invoice.getTenant().getId()),
                        overdueEvent
                );

                System.out.println("[KAFKA PRODUCER] Published overdue event for Invoice #" + invoice.getId() + " to Kafka topic.");
            }
        }
    }
}