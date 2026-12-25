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
class InvoiceLifecycleTest {

    private static final String PASSWORD = "S3cure-pass-123";

    private record Account(long id, String token) {}
    private record Bill(Account account, long id) {}
    private record Outcome(String action, int status) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void payingAPendingInvoiceMarksItPaid() throws Exception {
        Bill bill = newBill();
        MockHttpServletResponse res = act(bill.account(), bill.id(), "pay");
        assertEquals(200, res.getStatus());
        assertEquals("PAID", body(res).path("status").asText());
        assertEquals("PAID", status(bill));
    }

    @Test
    void payingTwiceIsSafe() throws Exception {
        Bill bill = newBill();
        assertEquals(200, act(bill.account(), bill.id(), "pay").getStatus());
        assertEquals(200, act(bill.account(), bill.id(), "pay").getStatus());
        assertEquals("PAID", status(bill));
    }

    @Test
    void cancellingAPendingInvoiceMarksItCancelled() throws Exception {
        Bill bill = newBill();
        assertEquals(200, act(bill.account(), bill.id(), "cancel").getStatus());
        assertEquals("CANCELLED", status(bill));
    }

    @Test
    void anOverdueInvoiceCanBePaid() throws Exception {
        Bill bill = newBill();
        jdbc.update("update invoices set status = 'OVERDUE' where id = ?", bill.id());
        assertEquals(200, act(bill.account(), bill.id(), "pay").getStatus());
        assertEquals("PAID", status(bill));
    }

    @Test
    void cancellingAPaidInvoiceIs409() throws Exception {
        Bill bill = newBill();
        assertEquals(200, act(bill.account(), bill.id(), "pay").getStatus());
        assertEquals(409, act(bill.account(), bill.id(), "cancel").getStatus());
        assertEquals("PAID", status(bill));
    }

    @Test
    void payingACancelledInvoiceIs409() throws Exception {
        Bill bill = newBill();
        assertEquals(200, act(bill.account(), bill.id(), "cancel").getStatus());
        assertEquals(409, act(bill.account(), bill.id(), "pay").getStatus());
        assertEquals("CANCELLED", status(bill));
    }

    @Test
    void anotherTenantGets404AndNothingChanges() throws Exception {
        Bill bill = newBill();
        Account other = newAccount();
        assertEquals(404, act(other, bill.id(), "pay").getStatus());
        assertEquals(404, act(other, bill.id(), "cancel").getStatus());
        assertEquals("PENDING", status(bill));
    }

    @Test
    void unknownInvoiceIs404() throws Exception {
        assertEquals(404, act(newAccount(), 999_999_999L, "pay").getStatus());
    }

    @Test
    void missingTokenIs401() throws Exception {
        Bill bill = newBill();
        MockHttpServletResponse res = send(post("/api/tenants/" + bill.account().id()
                + "/invoices/" + bill.id() + "/pay"), null);
        assertEquals(401, res.getStatus());
        assertEquals("PENDING", status(bill));
    }

    @Test
    void concurrentPayAndCancelHaveOneWinner() throws Exception {
        Bill bill = newBill();
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Outcome>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                String action = i % 2 == 0 ? "pay" : "cancel";
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return new Outcome(action, act(bill.account(), bill.id(), action).getStatus());
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS)); // rethrows worker errors
            }
            List<Outcome> won = outcomes.stream().filter(o -> o.status() == 200).toList();
            assertEquals(4, won.size(), outcomes.toString());
            assertEquals(1, won.stream().map(Outcome::action).distinct().count(), outcomes.toString());
            assertEquals(4, outcomes.stream().filter(o -> o.status() == 409).count(), outcomes.toString());
            assertEquals(won.get(0).action().equals("pay") ? "PAID" : "CANCELLED", status(bill));
        } finally {
            pool.shutdownNow();
        }
    }
    private String status(Bill bill) {
        return jdbc.queryForObject("select status from invoices where id = ?", String.class, bill.id());
    }

    private MockHttpServletResponse act(Account a, long invoiceId, String action) throws Exception {
        return send(post("/api/tenants/" + a.id() + "/invoices/" + invoiceId + "/" + action), a.token());
    }

    private static String tag() { return UUID.randomUUID().toString().substring(0, 8); }

    private Account newAccount() throws Exception {
        String email = tag() + "@test.example";
        MockHttpServletResponse created = send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag(), "adminEmail", email, "password", PASSWORD)), null);
        assertEquals(201, created.getStatus());
        MockHttpServletResponse login = send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)), null);
        return new Account(body(created).get("id").asLong(), body(login).get("token").asText());
    }

    private Bill newBill() throws Exception {
        Account a = newAccount();
        MockHttpServletResponse customer = send(json("/api/tenants/" + a.id() + "/customers",
                Map.of("name", "Customer", "email", tag() + "@cust.example")), a.token());
        assertEquals(201, customer.getStatus());
        MockHttpServletResponse invoice = send(post("/api/tenants/" + a.id() + "/invoices")
                .param("customerId", body(customer).get("id").asText())
                .param("description", "manual")
                .param("amount", "10.00"), a.token());
        assertEquals(201, invoice.getStatus());
        return new Bill(a, body(invoice).get("id").asLong());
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