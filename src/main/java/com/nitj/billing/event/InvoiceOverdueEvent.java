package com.nitj.billing.event;

import com.nitj.billing.enums.AgingBucket;

import java.math.BigDecimal;

public class InvoiceOverdueEvent {
    private final Long invoiceId;
    private final Long tenantId;
    private final String customerEmail;
    private final BigDecimal outstandingAmount;
    private final long daysOverdue;
    private final AgingBucket agingBucket;

    public InvoiceOverdueEvent(Long invoiceId, Long tenantId, String customerEmail,
                               BigDecimal outstandingAmount, long daysOverdue, AgingBucket agingBucket) {
        this.invoiceId = invoiceId;
        this.tenantId = tenantId;
        this.customerEmail = customerEmail;
        this.outstandingAmount = outstandingAmount;
        this.daysOverdue = daysOverdue;
        this.agingBucket = agingBucket;
    }

    public Long getInvoiceId() {
        return invoiceId;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public BigDecimal getOutstandingAmount() {
        return outstandingAmount;
    }

    public long getDaysOverdue() {
        return daysOverdue;
    }

    public AgingBucket getAgingBucket() {
        return agingBucket;
    }
}
