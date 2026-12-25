package com.nitj.billing.controller;

import com.nitj.billing.dto.SubscriptionResponse;
import com.nitj.billing.security.TenantPrincipal;
import com.nitj.billing.service.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tenants/{tenantId}/subscriptions")
public class SubscriptionController {
    @Autowired
    private SubscriptionService subscriptionService;

    @PostMapping
    public ResponseEntity<SubscriptionResponse> startSubscription(@AuthenticationPrincipal TenantPrincipal principal,
                                                                  @RequestParam Long customerId,
                                                                  @RequestParam Long planId) {
        return new ResponseEntity<>(SubscriptionResponse.from(
                subscriptionService.createSubscription(principal.tenantId(), customerId, planId)),
                HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<SubscriptionResponse>> getAllSubscriptions(
            @AuthenticationPrincipal TenantPrincipal principal) {
        return ResponseEntity.ok(subscriptionService.getSubscriptionsByTenant(principal.tenantId())
                .stream().map(SubscriptionResponse::from).toList());
    }
}