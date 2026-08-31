package com.nitj.billing.service;

import com.nitj.billing.event.InvoiceOverdueEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    @EventListener
    public void handleInvoiceOverdueEvent(InvoiceOverdueEvent event) {
            System.out.println("==================================================================");
        System.out.println("[OVERDUE EVENT DISPATCHED]");
        System.out.println("Tenant ID        : " + event.getTenantId());
        System.out.println("Invoice ID       : " + event.getInvoiceId());
        System.out.println("Recipient Email  : " + event.getCustomerEmail());
        System.out.println("Outstanding Balance: ₹" + event.getOutstandingAmount());
        System.out.println("Days Overdue     : " + event.getDaysOverdue() + " days");
        System.out.println("Aging Category   : " + event.getAgingBucket());
        switch (event.getAgingBucket()){
            case BUCKET_30:
                System.out.println("Action Required :Dispatch friendly payment reminder.");
                break;
            case BUCKET_60:
                System.out.println("Action Required :Dispatch urgent notice; apply late fee warning.");
                break;
            case BUCKET_90_PLUS:
                System.out.println("Action Required :Escalate to collections; queue subscription suspension.");
                break;
            default:
                break;
        }
        System.out.println("==================================================================");        }
}
