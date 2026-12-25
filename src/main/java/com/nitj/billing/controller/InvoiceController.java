package com.nitj.billing.controller;

import com.nitj.billing.dto.InvoiceResponse;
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

@RestController
@RequestMapping("/api/tenants/{tenantId}/invoices")
public class InvoiceController {
    @Autowired
    private InvoiceService invoiceService;
    @Autowired
    private IdempotencyService idempotencyService;
    @PostMapping
    public ResponseEntity<?> createManualInvoice(
            @AuthenticationPrincipal TenantPrincipal principal,
            @RequestParam Long customerId,
            @RequestParam @NotBlank @Size(max = 255) String description,
            @RequestParam @Positive @Digits(integer = 8, fraction = 4) BigDecimal amount,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        Long tenantId = principal.tenantId();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return new ResponseEntity<>(
                    InvoiceResponse.from(invoiceService.generateInvoice(tenantId, customerId, description, amount)),
                    HttpStatus.CREATED);
        }
        String canonical = customerId + "\n" + amount.stripTrailingZeros().toPlainString() + "\n" + description;
        IdempotencyService.StoredResponse stored = idempotencyService.execute(
                tenantId, idempotencyKey, "/api/tenants/" + tenantId + "/invoices", canonical,
                HttpStatus.CREATED.value(),
                () -> InvoiceResponse.from(
                        invoiceService.generateInvoice(tenantId, customerId, description, amount)));
        return ResponseEntity.status(stored.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(stored.payload());
    }
    @GetMapping
    public ResponseEntity<List<Invoice>> getAllInvoices(@AuthenticationPrincipal TenantPrincipal principal) {
        return ResponseEntity.ok(invoiceService.getInvoicesByTenant(principal.tenantId()));
    }
    @PostMapping("/{invoiceId}/pay")
    public InvoiceResponse pay(@AuthenticationPrincipal TenantPrincipal principal,
                               @PathVariable Long invoiceId) {
        return invoiceService.pay(principal.tenantId(), invoiceId);
    }

    @PostMapping("/{invoiceId}/cancel")
    public InvoiceResponse cancel(@AuthenticationPrincipal TenantPrincipal principal,
                                  @PathVariable Long invoiceId) {
        return invoiceService.cancel(principal.tenantId(), invoiceId);
    }
}