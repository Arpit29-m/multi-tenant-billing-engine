package com.nitj.billing.dto;

import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.model.Invoice;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record InvoiceResponse(Long id, Long customerId, InvoiceStatus status, BigDecimal totalAmount,
                              LocalDateTime issueDate, LocalDateTime dueDate, List<Line> lineItems) {

    public record Line(String description, BigDecimal amount) {}

    public static InvoiceResponse from(Invoice invoice) {
        return new InvoiceResponse(invoice.getId(), invoice.getCustomer().getId(), invoice.getStatus(),
                invoice.getTotalAmount(), invoice.getIssueDate(), invoice.getDueDate(),
                invoice.getLineItems().stream()
                        .map(item -> new Line(item.getDescription(), item.getAmount()))
                        .toList());
    }
}