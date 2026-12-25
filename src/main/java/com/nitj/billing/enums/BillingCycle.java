package com.nitj.billing.enums;

import java.time.LocalDateTime;

public enum BillingCycle {
    MONTHLY, ANNUAL;

    public LocalDateTime advance(LocalDateTime from) {
        return this == ANNUAL ? from.plusYears(1) : from.plusMonths(1);
    }

    public LocalDateTime previous(LocalDateTime from) {
        return this == ANNUAL ? from.minusYears(1) : from.minusMonths(1);
    }
}