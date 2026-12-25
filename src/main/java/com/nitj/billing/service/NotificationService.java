package com.nitj.billing.service;

import com.nitj.billing.config.KafkaTopicConfig;
import com.nitj.billing.event.InvoiceOverdueEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    @KafkaListener(
            topics = KafkaTopicConfig.OVERDUE_INVOICES,
            groupId = "billing-notifications-group"
    )
    public void consumeOverdueNotification(InvoiceOverdueEvent event) {
        System.out.println("==================================================================");
        System.out.println("[KAFKA NOTIFICATION CONSUMER RECEIVED MESSAGE]");
        System.out.println("Tenant ID          : " + event.tenantId());
        System.out.println("Invoice ID         : " + event.invoiceId());
        System.out.println("Customer Email     : " + event.customerEmail());
        System.out.println("Outstanding Balance: ₹" + event.outstandingAmount());
        System.out.println("Days Overdue       : " + event.daysOverdue() + " days");
        System.out.println("Aging Category     : " + event.agingBucket());
        switch (event.agingBucket()) {
            case BUCKET_30:
                System.out.println("Action Dispatched  : Level 1 Gentle Reminder Sent.");
                break;
            case BUCKET_60:
                System.out.println("Action Dispatched  : Level 2 Urgent Escalation Notice Sent.");
                break;
            case BUCKET_90_PLUS:
                System.out.println("Action Dispatched  : Level 3 Final Notice & Service Freeze Warning Sent.");
                break;
            default:
                break;
        }
        System.out.println("==================================================================");
    }
}
