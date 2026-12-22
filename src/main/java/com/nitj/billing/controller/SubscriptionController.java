package com.nitj.billing.controller;

import com.nitj.billing.model.Subscription;
import com.nitj.billing.security.TenantPrincipal;
import com.nitj.billing.service.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin
@RestController
@RequestMapping("/api/tenants/{tenantId}/subscriptions")
public class SubscriptionController {
    @Autowired
    private SubscriptionService subscriptionService;

    @PostMapping
    public ResponseEntity<Subscription> startSubscription(@AuthenticationPrincipal TenantPrincipal principal,
                                                          @RequestParam Long customerId,
                                                          @RequestParam Long planId) {
        Subscription sub = subscriptionService.createSubscription(principal.tenantId(), customerId, planId);
        return new ResponseEntity<>(sub, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<Subscription>> getAllSubscriptions(@AuthenticationPrincipal TenantPrincipal principal) {
        return ResponseEntity.ok(subscriptionService.getSubscriptionsByTenant(principal.tenantId()));
    }
}