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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
public class OptimisticLockingIntegrationTest {
    static {
        System.setProperty("user.timezone", "Asia/Kolkata");
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
    }

    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private CustomerRepository customerRepository;

    private Long testInvoiceId;

    @BeforeEach
    void setupTestData() {
        long timestamp = System.currentTimeMillis();
        Tenant tenant = new Tenant();
        tenant.setCompanyName("Concurrency Test Tenant " + timestamp);
        tenant.setAdminEmail("admin." + timestamp + "@nitj.com");
        tenant = tenantRepository.save(tenant);
        Customer customer = new Customer();
        customer.setName("Concurrent Client");
        customer.setEmail("client." + timestamp + "@concurrency.test");
        customer.setTenant(tenant);
        customer = customerRepository.save(customer);

        Invoice invoice = new Invoice();
        invoice.setTenant(tenant);
        invoice.setCustomer(customer);
        invoice.setTotalAmount(new BigDecimal("500.00"));
        invoice.setStatus(InvoiceStatus.PENDING);

        Invoice saved = invoiceRepository.save(invoice);
        this.testInvoiceId = saved.getId();
    }

    @Test
    @DisplayName("Verify @Version Optimistic Locking catches concurrent modification race conditions")
    void testConcurrentInvoiceUpdates_ThrowsOptimisticLockException() throws InterruptedException {
        int numberOfThreads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch finishLatch = new CountDownLatch(numberOfThreads);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger collisionCount = new AtomicInteger(0);

        for (int i = 0; i < numberOfThreads; i++) {
            final int threadId = i;
            executor.submit(() -> {
                try {
                    Invoice invoice = invoiceRepository.findById(testInvoiceId).orElseThrow();
                    startLatch.await();
                    if (threadId == 0) {
                        invoice.setStatus(InvoiceStatus.PAID);
                    } else {
                        invoice.setTotalAmount(new BigDecimal("999.00"));
                    }
                    invoiceRepository.saveAndFlush(invoice);
                    successCount.incrementAndGet();

                } catch (ObjectOptimisticLockingFailureException e) {
                    collisionCount.incrementAndGet();
                } catch (Exception e) {
                    if (e.getMessage() != null && (e.getMessage().contains("Row was updated or deleted by another transaction") ||
                            e.getMessage().contains("optimistic lock"))) {
                        collisionCount.incrementAndGet();
                    }
                } finally {
                    finishLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        finishLatch.await();
        executor.shutdown();

        assertEquals(1, successCount.get(), "Exactly one concurrent transaction should succeed.");
        assertEquals(1, collisionCount.get(), "The colliding concurrent transaction must trigger an optimistic lock collision.");

        Invoice finalInvoice = invoiceRepository.findById(testInvoiceId).orElseThrow();
        assertTrue(finalInvoice.getVersion() > 0, "Database row version should have incremented.");
    }
}