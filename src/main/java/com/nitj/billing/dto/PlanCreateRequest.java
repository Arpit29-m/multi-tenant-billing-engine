package com.nitj.billing.dto;

import java.math.BigDecimal;

public record PlanCreateRequest(String planName, BigDecimal price, String billingCycle, String currency) {
}
