package com.nitj.billing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
class IdempotencyConcurrencyTest {

    private static final String PASSWORD = "S3cure-pass-123";
    private static final int THREADS = 8;

    private record Account(long id, String token, long customerId) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void concurrentRetriesCreateOneInvoice() throws Exception {
        Account a = newAccount();
        String key = key();
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return invoice(a, a.customerId(), "10.00", key);
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<String> bodies = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                MockHttpServletResponse res = future.get(30, TimeUnit.SECONDS); // rethrows worker errors
                assertEquals(201, res.getStatus());
                bodies.add(res.getContentAsString());
            }
            assertEquals(1, bodies.stream().distinct().count(), "every retry must get the same response");
            assertEquals(1, invoiceCount(a));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void sameKeyIsIndependentPerTenant() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        String key = key();
        MockHttpServletResponse first = invoice(a, a.customerId(), "10.00", key);
        MockHttpServletResponse second = invoice(b, b.customerId(), "20.00", key);
        assertEquals(201, first.getStatus());
        assertEquals(201, second.getStatus());
        assertNotEquals(first.getContentAsString(), second.getContentAsString(), "tenant B saw tenant A's response");
        assertEquals(1, invoiceCount(b));
    }

    @Test
    void changedPayloadIs409AndCreatesNothing() throws Exception {
        Account a = newAccount();
        String key = key();
        assertEquals(201, invoice(a, a.customerId(), "10.00", key).getStatus());
        assertEquals(409, invoice(a, a.customerId(), "99.00", key).getStatus());
        assertEquals(1, invoiceCount(a));
    }

    @Test
    void equivalentAmountIsTheSameRequest() throws Exception {
        Account a = newAccount();
        String key = key();
        MockHttpServletResponse first = invoice(a, a.customerId(), "10", key);
        MockHttpServletResponse retry = invoice(a, a.customerId(), "10.00", key);
        assertEquals(201, retry.getStatus());
        assertEquals(first.getContentAsString(), retry.getContentAsString());
        assertEquals(1, invoiceCount(a));
    }

    @Test
    void responseIsADtoNotTheEntity() throws Exception {
        Account a = newAccount();
        JsonNode body = body(invoice(a, a.customerId(), "10.00", key()));
        assertEquals(a.customerId(), body.path("customerId").asLong());
        assertFalse(body.has("tenant"));
        assertFalse(body.has("customer"));
        assertEquals(1, body.path("lineItems").size());
    }

    @Test
    void expiredKeyCanBeReused() throws Exception {
        Account a = newAccount();
        String key = key();
        assertEquals(201, invoice(a, a.customerId(), "10.00", key).getStatus());
        assertEquals(1, jdbc.update(
                "update idempotency_keys set expires_at = expires_at - interval '2 days' where tenant_id = ?", a.id()));
        assertEquals(201, invoice(a, a.customerId(), "99.00", key).getStatus());
        assertEquals(2, invoiceCount(a));
    }

    @Test
    void failedRequestDoesNotConsumeTheKey() throws Exception {
        Account a = newAccount();
        String key = key();
        assertEquals(404, invoice(a, 999_999_999L, "10.00", key).getStatus());
        assertEquals(201, invoice(a, a.customerId(), "10.00", key).getStatus());
    }

    @Test
    void overlongKeyIs400() throws Exception {
        Account a = newAccount();
        assertEquals(400, invoice(a, a.customerId(), "10.00", "k".repeat(256)).getStatus());
        assertEquals(0, invoiceCount(a));
    }
    private static String key() { return UUID.randomUUID().toString(); }

    private Account newAccount() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String email = tag + "@test.example";
        MockHttpServletResponse created = send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag, "adminEmail", email, "password", PASSWORD)), null);
        assertEquals(201, created.getStatus());
        long id = body(created).get("id").asLong();
        MockHttpServletResponse login = send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)), null);
        String token = body(login).get("token").asText();
        MockHttpServletResponse customer = send(json("/api/tenants/" + id + "/customers",
                Map.of("name", "Customer", "email", tag + "@cust.example")), token);
        assertEquals(201, customer.getStatus());
        return new Account(id, token, body(customer).get("id").asLong());
    }

    private MockHttpServletResponse invoice(Account a, long customerId, String amount, String key) throws Exception {
        return send(post("/api/tenants/" + a.id() + "/invoices")
                .header("Idempotency-Key", key)
                .param("customerId", String.valueOf(customerId))
                .param("description", "manual")
                .param("amount", amount), a.token());
    }

    private int invoiceCount(Account a) {
        return jdbc.queryForObject("select count(*) from invoices where tenant_id = ?", Integer.class, a.id());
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
