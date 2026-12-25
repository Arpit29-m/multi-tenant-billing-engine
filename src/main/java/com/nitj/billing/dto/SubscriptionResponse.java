package com.nitj.billing.dto;

import com.nitj.billing.enums.SubscriptionStatus;
import com.nitj.billing.model.Subscription;

import java.time.LocalDateTime;

public record SubscriptionResponse(Long id, Long customerId, Long planId, SubscriptionStatus status,
                                   LocalDateTime startDate, LocalDateTime nextBillingDate) {

    public static SubscriptionResponse from(Subscription s) {
        return new SubscriptionResponse(s.getId(), s.getCustomer().getId(), s.getPlan().getId(),
                s.getStatus(), s.getStartDate(), s.getNextBillingDate());
    }
}
