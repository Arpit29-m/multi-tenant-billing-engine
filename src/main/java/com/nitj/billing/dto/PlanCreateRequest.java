package com.nitj.billing.dto;

import com.nitj.billing.enums.BillingCycle;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record PlanCreateRequest(
        @NotBlank String planName,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 4) BigDecimal price,
        @NotNull BillingCycle billingCycle,
        @NotBlank String currency) {
}
