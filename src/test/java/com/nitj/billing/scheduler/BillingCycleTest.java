package com.nitj.billing.scheduler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.repository.CustomerRepository;
import com.nitj.billing.repository.InvoiceRepository;
import com.nitj.billing.repository.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class BillingCycleTest {

    private static final String PASSWORD = "S3cure-pass-123";

    private record Account(long id, String token) {}
    private record Contract(Account account, long customerId, long subscriptionId) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private BillingScheduler scheduler;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private CustomerRepository customerRepository;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void cancelTestSubscriptions() {
        created.forEach(id -> jdbc.update("update subscriptions set status = 'CANCELLED' where id = ?", id));
        created.clear();
    }

    @Test
    void twoCyclesBillEachPeriodOnce() throws Exception {
        Contract c = contract("100.00", "MONTHLY");
        age(c, "3 months");
        usageDaysAgo(c, "10", 75);
        usageDaysAgo(c, "2.5", 45);

        scheduler.processDailySubscriptionBilling();
        scheduler.processDailySubscriptionBilling();

        List<BigDecimal> totals = jdbc.queryForList(
                "select total_amount from invoices where customer_id = ? order by id",
                BigDecimal.class, c.customerId());
        assertEquals(2, totals.size());
        assertEquals(0, new BigDecimal("101.00").compareTo(totals.get(0)), totals.toString());
        assertEquals(0, new BigDecimal("100.25").compareTo(totals.get(1)), totals.toString());

        List<String> lines = jdbc.queryForList(
                "select li.description from invoice_line_items li join invoices i on li.invoice_id = i.id " +
                        "where i.customer_id = ? order by li.id", String.class, c.customerId());
        assertEquals(4, lines.size());
        assertTrue(lines.get(3).contains("2.5 API_CALLS"), lines.get(3));
    }

    @Test
    void oneFailingSubscriptionDoesNotRollBackTheRun() throws Exception {
        Contract bad = contract("99999999", "MONTHLY");   // base + usage overflows numeric(12,4)
        Contract good = contract("100.00", "MONTHLY");
        age(bad, "35 days");
        age(good, "35 days");
        usageDaysAgo(bad, "100", 10);

        scheduler.processDailySubscriptionBilling();

        assertEquals(0, invoiceCount(bad));
        assertEquals(1, invoiceCount(good));
    }

    @Test
    void concurrentRunsBillOnce() throws Exception {
        Contract c = contract("100.00", "MONTHLY");
        age(c, "35 days");
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    scheduler.processDailySubscriptionBilling();
                    return null;
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS); // rethrows worker errors
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, invoiceCount(c));
    }

    @Test
    void annualPlanAdvancesOneYear() throws Exception {
        Contract c = contract("1200.00", "ANNUAL");
        age(c, "13 months");
        LocalDateTime before = nextBillingDate(c);
        scheduler.processDailySubscriptionBilling();
        assertEquals(before.plusYears(1), nextBillingDate(c));
        assertEquals(1, invoiceCount(c));
    }

    @Test
    void subscriptionThatIsNotDueIsNotBilled() throws Exception {
        Contract c = contract("100.00", "MONTHLY");
        scheduler.processDailySubscriptionBilling();
        assertEquals(0, invoiceCount(c));
    }

    @Test
    void explicitIssueDateIsKept() throws Exception {
        Contract c = contract("100.00", "MONTHLY");
        LocalDateTime issued = LocalDateTime.of(2026, 1, 15, 10, 30);
        Invoice invoice = new Invoice();
        invoice.setTenant(tenantRepository.getReferenceById(c.account().id()));
        invoice.setCustomer(customerRepository.getReferenceById(c.customerId()));
        invoice.setStatus(InvoiceStatus.PENDING);
        invoice.setTotalAmount(new BigDecimal("1.00"));
        invoice.setIssueDate(issued);
        Long id = invoiceRepository.saveAndFlush(invoice).getId();
        assertEquals(issued, invoiceRepository.findById(id).orElseThrow().getIssueDate());
    }

    @Test
    void unknownBillingCycleIs400() throws Exception {
        assertEquals(400, plan(newAccount(), "10.00", "WEEKLY").getStatus());
    }

    @Test
    void anotherTenantsCustomerCannotReceiveUsage() throws Exception {
        Contract c = contract("100.00", "MONTHLY");
        assertEquals(404, usage(newAccount(), c.customerId(), "1").getStatus());
    }
    private void age(Contract c, String interval) {
        jdbc.update("update subscriptions set start_date = start_date - cast(? as interval), " +
                        "next_billing_date = next_billing_date - cast(? as interval) where id = ?",
                interval, interval, c.subscriptionId());
    }

    private void usageDaysAgo(Contract c, String quantity, int days) throws Exception {
        MockHttpServletResponse res = usage(c.account(), c.customerId(), quantity);
        assertEquals(201, res.getStatus());
        jdbc.update("update usage_events set \"timestamp\" = \"timestamp\" - cast(? as interval) where id = ?",
                days + " days", body(res).get("id").asLong());
    }

    private int invoiceCount(Contract c) {
        return jdbc.queryForObject("select count(*) from invoices where customer_id = ?",
                Integer.class, c.customerId());
    }

    private LocalDateTime nextBillingDate(Contract c) {
        return jdbc.queryForObject("select next_billing_date from subscriptions where id = ?",
                LocalDateTime.class, c.subscriptionId());
    }

    private static String tag() { return UUID.randomUUID().toString().substring(0, 8); }

    private Account newAccount() throws Exception {
        String email = tag() + "@test.example";
        MockHttpServletResponse onboarded = send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag(), "adminEmail", email, "password", PASSWORD)), null);
        assertEquals(201, onboarded.getStatus());
        MockHttpServletResponse login = send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)), null);
        return new Account(body(onboarded).get("id").asLong(), body(login).get("token").asText());
    }

    private Contract contract(String price, String cycle) throws Exception {
        Account a = newAccount();
        MockHttpServletResponse customer = send(json("/api/tenants/" + a.id() + "/customers",
                Map.of("name", "Customer", "email", tag() + "@cust.example")), a.token());
        assertEquals(201, customer.getStatus());
        long customerId = body(customer).get("id").asLong();
        MockHttpServletResponse plan = plan(a, price, cycle);
        assertEquals(201, plan.getStatus());
        MockHttpServletResponse sub = send(post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(customerId))
                .param("planId", body(plan).get("id").asText()), a.token());
        assertEquals(201, sub.getStatus());
        long subscriptionId = body(sub).get("id").asLong();
        created.add(subscriptionId);
        return new Contract(a, customerId, subscriptionId);
    }

    private MockHttpServletResponse plan(Account a, String price, String cycle) throws Exception {
        return send(json("/api/tenants/" + a.id() + "/plans", Map.of(
                "planName", "Gold", "price", price, "billingCycle", cycle, "currency", "INR")), a.token());
    }

    private MockHttpServletResponse usage(Account a, long customerId, String quantity) throws Exception {
        return send(post("/api/tenants/" + a.id() + "/usage/events")
                .param("customerId", String.valueOf(customerId))
                .param("metricName", "API_CALLS")
                .param("quantity", quantity), a.token());
    }

    private MockHttpServletRequestBuilder json(String url, Map<String, Object> body) throws Exception {
        return post(url).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private JsonNode body(MockHttpServletResponse res) throws Exception {
        return mapper.readTree(res.getContentAsString());
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder builder, String token) throws Exception {
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return mvc.perform(builder).andReturn().getResponse();
    }
}