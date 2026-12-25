package com.nitj.billing.service;

import com.nitj.billing.enums.BillingCycle;
import com.nitj.billing.enums.SubscriptionStatus;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.model.InvoiceLineItem;
import com.nitj.billing.model.Subscription;
import com.nitj.billing.repository.InvoiceRepository;
import com.nitj.billing.repository.SubscriptionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class BillingService {
    private static final String METRIC = "API_CALLS";
    private static final BigDecimal RATE = new BigDecimal("0.10");

    @Autowired
    private SubscriptionRepository subscriptionRepository;
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private InvoiceService invoiceService;
    @Autowired
    private UsageService usageService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean billSubscription(Long subscriptionId, LocalDateTime now) {
        Subscription sub = subscriptionRepository.findByIdForUpdate(subscriptionId).orElse(null);
        if (sub == null || sub.getStatus() != SubscriptionStatus.ACTIVE
                || sub.getNextBillingDate() == null || sub.getNextBillingDate().isAfter(now)) {
            return false;
        }
        BillingCycle cycle = sub.getPlan().getBillingCycle();
        LocalDateTime periodEnd = sub.getNextBillingDate();
        LocalDateTime periodStart = invoiceRepository.findLastPeriodEnd(subscriptionId)
                .orElseGet(() -> firstPeriodStart(sub, cycle));

        Invoice invoice = invoiceService.generateInvoice(sub.getTenant().getId(), sub.getCustomer().getId(),
                sub.getPlan().getPlanName() + " - Base Subscription Fee", sub.getPlan().getPrice());
        invoice.setBillingPeriod(subscriptionId, periodStart, periodEnd);

        sub.getPlan().effectiveRates().forEach((metric, rate) -> {
            BigDecimal units = usageService.getUsageSum(subscriptionId, metric, periodStart, periodEnd);
            if (units == null || units.signum() <= 0) {
                return;
            }
            BigDecimal charge = units.multiply(rate).setScale(4, java.math.RoundingMode.HALF_UP);
            InvoiceLineItem metered = new InvoiceLineItem();
            metered.setDescription("Metered usage: " + units.stripTrailingZeros().toPlainString() + " " + metric
                    + " @ " + rate.stripTrailingZeros().toPlainString());
            metered.setAmount(charge);
            invoice.addLineItem(metered);
            invoice.setTotalAmount(invoice.getTotalAmount().add(charge));
        });
        sub.setNextBillingDate(cycle.advance(periodEnd));
        return true;
    }
    private static LocalDateTime firstPeriodStart(Subscription sub, BillingCycle cycle) {
        LocalDateTime previous = cycle.previous(sub.getNextBillingDate());
        return sub.getStartDate().isAfter(previous) ? sub.getStartDate() : previous;
    }
}