package com.nitj.billing.controller;

import com.nitj.billing.dto.CustomerCreateRequest;
import com.nitj.billing.model.Customer;
import com.nitj.billing.security.TenantPrincipal;
import com.nitj.billing.service.CustomerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin
@RestController
@RequestMapping("/api/tenants/{tenantId}/customers")
public class CustomerController {
    @Autowired
    private CustomerService customerService;

    @PostMapping
    public ResponseEntity<Customer> registerCustomer(@AuthenticationPrincipal TenantPrincipal principal,
                                                     @RequestBody CustomerCreateRequest request) {
        return new ResponseEntity<>(customerService.createCustomer(principal.tenantId(), request), HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<Customer>> getCustomersForTenant(@AuthenticationPrincipal TenantPrincipal principal) {
        return ResponseEntity.ok(customerService.getCustomersByTenant(principal.tenantId()));
    }
}