package com.nitj.billing.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.model.IdempotencyRecord;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.security.TenantPrincipal;
import com.nitj.billing.service.IdempotencyService;
import com.nitj.billing.service.InvoiceService;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/tenants/{tenantId}/invoices")
public class InvoiceController {
    @Autowired
    private InvoiceService invoiceService;
    @Autowired
    private IdempotencyService idempotencyService;
    @Autowired
    private ObjectMapper objectMapper;

    @PostMapping
    public ResponseEntity<?> createManualInvoice(
            @AuthenticationPrincipal TenantPrincipal principal,
            @RequestParam Long customerId,
            @RequestParam @NotBlank @Size(max = 255) String description,
            @RequestParam @Positive @Digits(integer = 8, fraction = 4) BigDecimal amount,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        Long tenantId = principal.tenantId();
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
            Optional<IdempotencyRecord> existingRecord = idempotencyService.getRecord(idempotencyKey);
            if (existingRecord.isPresent()) {
                return ResponseEntity
                        .status(existingRecord.get().getResponseStatus())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(existingRecord.get().getResponsePayload());
            }
        }
        Invoice customInvoice = invoiceService.generateInvoice(tenantId, customerId, description, amount);
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
            try {
                String jsonPayload = objectMapper.writeValueAsString(customInvoice);
                idempotencyService.saveRecord(
                        idempotencyKey,
                        "/api/tenants/" + tenantId + "/invoices",
                        jsonPayload,
                        HttpStatus.CREATED.value()
                );
            } catch (Exception e) {
                System.err.println("Failed to cache idempotency record:" + e.getMessage());
            }
        }
        return new ResponseEntity<>(customInvoice, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<Invoice>> getAllInvoices(@AuthenticationPrincipal TenantPrincipal principal) {
        return ResponseEntity.ok(invoiceService.getInvoicesByTenant(principal.tenantId()));
    }
}