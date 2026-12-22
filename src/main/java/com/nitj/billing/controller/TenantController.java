package com.nitj.billing.controller;

import com.nitj.billing.dto.TenantOnboardRequest;
import com.nitj.billing.dto.TenantResponse;
import com.nitj.billing.service.TenantService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


@CrossOrigin
@RestController
@RequestMapping("/api/tenants")
public class TenantController {
    @Autowired
    private TenantService tenantService;

    @SecurityRequirements
    @PostMapping("/onboard")
    public ResponseEntity<TenantResponse> onboardNewBusiness(@RequestBody TenantOnboardRequest request) {
        return new ResponseEntity<>(TenantResponse.from(tenantService.onboardTenant(request)), HttpStatus.CREATED);
    }
}
