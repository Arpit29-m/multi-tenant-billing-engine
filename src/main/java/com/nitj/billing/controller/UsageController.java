package com.nitj.billing.controller;

import com.nitj.billing.model.UsageEvent;
import com.nitj.billing.security.TenantPrincipal;
import com.nitj.billing.service.UsageService;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/tenants/{tenantId}/usage")
public class UsageController {
    @Autowired
    private UsageService usageService;

    @PostMapping("/events")
    public ResponseEntity<UsageEvent> ingestUsageEvent(@AuthenticationPrincipal TenantPrincipal principal,
                                                       @RequestParam Long customerId,
                                                       @RequestParam @NotBlank @Size(max = 255) String metricName,
                                                       @RequestParam @Positive @Digits(integer = 8, fraction = 4) BigDecimal quantity){
        UsageEvent event = usageService.recordUsage(principal.tenantId(), customerId, metricName, quantity);
        return new ResponseEntity<>(event, HttpStatus.CREATED);
    }
}