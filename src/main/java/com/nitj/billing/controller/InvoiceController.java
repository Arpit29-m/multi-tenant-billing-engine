package com.nitj.billing.controller;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.model.IdempotencyRecord;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.service.IdempotencyService;
import com.nitj.billing.service.InvoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;


@RestController
@CrossOrigin
@RequestMapping("/api/tenants/{tenantId}/invoices")
public class InvoiceController {
    @Autowired
    private InvoiceService invoiceService;
    @Autowired
    private IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper=new ObjectMapper();
    @PostMapping
    public ResponseEntity<?> createManualInvoice(
            @PathVariable Long tenantId,
            @RequestParam Long customerId,
            @RequestParam String description,
            @RequestParam BigDecimal amount,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        if(idempotencyKey!=null&&!idempotencyKey.trim().isEmpty()) {
            Optional<IdempotencyRecord> existingRecord=idempotencyService.getRecord(idempotencyKey);
            if(existingRecord.isPresent()){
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
    public ResponseEntity<List<Invoice>> getAllInvoices(@PathVariable Long tenantId) {
        List<Invoice> invoices = invoiceService.getInvoicesByTenant(tenantId);
        return new ResponseEntity<>(invoices, HttpStatus.OK);
    }
}
