package com.nitj.billing.service;

import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.model.Customer;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.CustomerRepository;
import com.nitj.billing.repository.InvoiceRepository;
import com.nitj.billing.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class InvoiceServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private InvoiceService invoiceService;

    private Tenant mockTenant;
    private Customer mockCustomer;

    @BeforeEach
    public void setUp() {
        mockTenant = new Tenant();
        mockTenant.setId(1L);
        mockTenant.setCompanyName("Alpha Corp Workspace");
        mockTenant.setAdminEmail("admin@alphacorp.com");

        mockCustomer = new Customer();
        mockCustomer.setId(5L);
        mockCustomer.setName("Jane Doe");
        mockCustomer.setEmail("jane.doe@example.com");
        mockCustomer.setTenant(mockTenant);
    }

    @Test
    @DisplayName("Should successfully generate a multi-tenant invoice with correct mathematical calculations and due date")
    public void testGenerateInvoice_Success() {
        Long tenantId = 1L;
        Long customerId = 5L;
        String description = "Gold Premium Plan Subscription Fee";
        BigDecimal baseAmount = new BigDecimal("999.00");

        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(mockTenant));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(mockCustomer));

        // Return the created invoice entity when save() is invoked
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice inv = invocation.getArgument(0);
            inv.setId(101L); // Simulate generated primary key
            return inv;
        });

        Invoice generatedInvoice = invoiceService.generateInvoice(tenantId, customerId, description, baseAmount);

        // Assertions
        assertNotNull(generatedInvoice, "The generated invoice should not be null.");
        assertEquals(InvoiceStatus.PENDING, generatedInvoice.getStatus(), "Initial invoice status must always be PENDING.");
        assertEquals(0, baseAmount.compareTo(generatedInvoice.getTotalAmount()), "The total calculated sum must match the base row element precisely.");
        assertEquals("Alpha Corp Workspace", generatedInvoice.getTenant().getCompanyName());
        assertEquals("Jane Doe", generatedInvoice.getCustomer().getName());

        // Validate 14-day due date window
        assertNotNull(generatedInvoice.getDueDate(), "The invoice due date must not be null.");
        assertTrue(generatedInvoice.getDueDate().isAfter(LocalDateTime.now().plusDays(13)), "The calendar due date must be offset securely by a 14-day grace window.");

        verify(invoiceRepository, times(1)).save(any(Invoice.class));
    }

    @Test
    @DisplayName("Should throw runtime exception immediately if an invalid tenant ID is passed")
    public void testGenerateInvoice_InvalidTenant_ThrowsException() {
        Long invalidTenantId = 999L;
        when(tenantRepository.findById(invalidTenantId)).thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            invoiceService.generateInvoice(invalidTenantId, 1L, "Test Service", new BigDecimal("50.00"));
        });

        assertTrue(exception.getMessage().contains("Tenant with ID 999 not found."));
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    @DisplayName("Should throw runtime exception immediately if an invalid customer ID is passed")
    public void testGenerateInvoice_InvalidCustomer_ThrowsException() {
        Long tenantId = 1L;
        Long invalidCustomerId = 888L;

        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(mockTenant));
        when(customerRepository.findById(invalidCustomerId)).thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            invoiceService.generateInvoice(tenantId, invalidCustomerId, "Test Service", new BigDecimal("50.00"));
        });

        assertTrue(exception.getMessage().contains("Customer with ID 888 not found."));
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }
}