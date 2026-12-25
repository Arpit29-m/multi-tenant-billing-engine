package com.nitj.billing.service;

import com.nitj.billing.dto.InvoiceResponse;
import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.exception.ConflictException;
import com.nitj.billing.exception.NotFoundException;
import com.nitj.billing.model.Customer;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.model.InvoiceLineItem;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.CustomerRepository;
import com.nitj.billing.repository.InvoiceRepository;
import com.nitj.billing.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class InvoiceService {
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private CustomerRepository customerRepository;

    @Transactional
    public Invoice generateInvoice(Long tenantId, Long customerId, String description, BigDecimal amount){
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new NotFoundException("Tenant with ID " + tenantId + " not found."));

        Customer customer = customerRepository.findByIdAndTenantId(customerId, tenantId)
                .orElseThrow(() -> new NotFoundException("Customer with ID " + customerId + " not found."));

        Invoice invoice = new Invoice();
        invoice.setTenant(tenant);
        invoice.setCustomer(customer);
        invoice.setStatus(InvoiceStatus.PENDING);
        invoice.setIssueDate(LocalDateTime.now());
        invoice.setDueDate(LocalDateTime.now().plusDays(14));
        invoice.setTotalAmount(amount);

        InvoiceLineItem lineItem = new InvoiceLineItem();
        lineItem.setDescription(description);
        lineItem.setAmount(amount);

        invoice.addLineItem(lineItem);

        return invoiceRepository.save(invoice);
    }
    public List<Invoice> getInvoicesByTenant(Long tenantId) {

        return invoiceRepository.findByTenantId(tenantId);
    }
    @Transactional
    public InvoiceResponse pay(Long tenantId, Long invoiceId) {
        return close(tenantId, invoiceId, InvoiceStatus.PAID);
    }

    @Transactional
    public InvoiceResponse cancel(Long tenantId, Long invoiceId) {
        return close(tenantId, invoiceId, InvoiceStatus.CANCELLED);
    }

    private InvoiceResponse close(Long tenantId, Long invoiceId, InvoiceStatus target) {
        Invoice invoice = invoiceRepository.findForUpdate(invoiceId, tenantId)
                .orElseThrow(() -> new NotFoundException("Invoice not found."));
        InvoiceStatus current = invoice.getStatus();
        if (current != target) {
            if (current != InvoiceStatus.PENDING && current != InvoiceStatus.OVERDUE) {
                throw new ConflictException("Invoice is already " + current + ".");
            }
            invoice.setStatus(target);
        }
        return InvoiceResponse.from(invoice);
    }
}
