package com.nitj.billing.event;

import com.nitj.billing.enums.AgingBucket;

import java.math.BigDecimal;

public record InvoiceOverdueEvent(Long invoiceId, Long tenantId, String customerEmail,
                                  BigDecimal outstandingAmount, long daysOverdue, AgingBucket agingBucket) {
}