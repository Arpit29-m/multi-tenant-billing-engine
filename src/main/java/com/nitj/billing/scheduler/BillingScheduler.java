package com.nitj.billing.scheduler;

import com.nitj.billing.enums.AgingBucket;
import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.enums.SubscriptionStatus;
import com.nitj.billing.repository.InvoiceRepository;
import com.nitj.billing.repository.SubscriptionRepository;
import com.nitj.billing.service.BillingService;
import com.nitj.billing.service.OverdueService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class BillingScheduler {

    @Autowired
    private SubscriptionRepository subscriptionRepository;
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private BillingService billingService;
    @Autowired
    private OverdueService overdueService;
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
    public void processOverdueAgingBuckets() {
        System.out.println("[AGING WORKER] Scanning for overdue invoices...");
        LocalDateTime now = LocalDateTime.now();
        List<Long> due = invoiceRepository.findAgingCandidates(
                List.of(InvoiceStatus.PENDING, InvoiceStatus.OVERDUE), now.minusDays(1),
                AgingBucket.BUCKET_90_PLUS);
        for (Long id : due) {
            try {
                if (overdueService.publishIfDue(id, now)) {
                    System.out.println("[KAFKA PRODUCER] Published overdue event for Invoice #" + id);
                }
            } catch (Exception e) {
                System.err.println("[AGING WORKER ERROR] Invoice ID: " + id + " - " + e.getMessage());
            }
        }
    }
}