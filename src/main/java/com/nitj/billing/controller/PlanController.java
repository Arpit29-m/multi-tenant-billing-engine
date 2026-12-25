package com.nitj.billing.controller;

import com.nitj.billing.dto.PlanCreateRequest;
import com.nitj.billing.model.Plan;
import com.nitj.billing.security.TenantPrincipal;
import com.nitj.billing.service.PlanService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tenants/{tenantId}/plans")
public class PlanController {
    @Autowired
    private PlanService planService;

    @PostMapping
    public ResponseEntity<Plan> createNewPlan(@AuthenticationPrincipal TenantPrincipal principal,
                                              @Valid @RequestBody PlanCreateRequest request) {
        return new ResponseEntity<>(planService.createPlan(principal.tenantId(), request), HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<Plan>> getAllPlansForTenant(@AuthenticationPrincipal TenantPrincipal principal) {
        return ResponseEntity.ok(planService.getPlansByTenant(principal.tenantId()));
    }
}
