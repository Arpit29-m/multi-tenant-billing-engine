package com.nitj.billing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class SubscriptionConcurrencyTest {

    private static final String PASSWORD = "S3cure-pass-123";
    private static final int THREADS = 8;

    private record Account(long id, String token) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Test
    void concurrentSubscribesLeaveOneActive() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        long plan = createPlan(a);
        assertOneWinner(race(i -> subscribeRequest(a, customer, plan), a.token()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from subscriptions where customer_id = ? and status = 'ACTIVE'",
                Integer.class, customer));
    }
    @Test
    void concurrentCustomersWithOneEmailLeaveOneRow() throws Exception {
        Account a = newAccount();
        String email = tag() + "@cust.example";
        Map<String, Object> body = Map.of("name", "Customer", "email", email);
        assertOneWinner(race(i -> json("/api/tenants/" + a.id() + "/customers", body), a.token()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from customers where tenant_id = ?", Integer.class, a.id()));
    }
    @Test
    void concurrentOnboardingIgnoresCompanyNameCase() throws Exception {
        String company = "Race-" + tag();
        assertOneWinner(race(i -> json("/api/tenants/onboard", Map.of(
                "companyName", i % 2 == 0 ? company.toUpperCase() : company.toLowerCase(),
                "adminEmail", tag() + "@race.example",
                "password", PASSWORD)), null));
    }
    @Test
    void customerEmailIsUniqueIgnoringCase() throws Exception {
        Account a = newAccount();
        String email = tag() + "@cust.example";
        assertEquals(201, customer(a, email).getStatus());
        assertEquals(409, customer(a, email.toUpperCase()).getStatus());
    }
    @Test
    void sameEmailIsAllowedForDifferentTenants() throws Exception {
        String email = tag() + "@cust.example";
        assertEquals(201, customer(newAccount(), email).getStatus());
        assertEquals(201, customer(newAccount(), email).getStatus());
    }
    @Test
    void newSubscriptionIsAllowedAfterCancellation() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        long plan = createPlan(a);
        assertEquals(201, subscribe(a, customer, plan).getStatus());
        jdbc.update("update subscriptions set status = 'CANCELLED' where customer_id = ?", customer);
        assertEquals(201, subscribe(a, customer, plan).getStatus());
    }

    @Test
    void databaseRejectsASecondActiveRow() throws Exception {
        Account a = newAccount();
        long id = body(subscribe(a, createCustomer(a), createPlan(a))).get("id").asLong();
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into subscriptions (customer_id, plan_id, tenant_id, status) " +
                        "select customer_id, plan_id, tenant_id, 'ACTIVE' from subscriptions where id = ?", id));
    }
    @Test
    void subscriptionResponseIsADto() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        long plan = createPlan(a);
        JsonNode body = body(subscribe(a, customer, plan));
        assertEquals(customer, body.path("customerId").asLong());
        assertEquals(plan, body.path("planId").asLong());
        assertFalse(body.has("customer"));
        assertFalse(body.has("plan"));
    }
    private interface Request {
        MockHttpServletRequestBuilder build() throws Exception;
    }
    private List<Integer> race(IntFunction<Object> factory, String token) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                Request request = (Request) factory.apply(i);
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return send(request.build(), token).getStatus();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(30, TimeUnit.SECONDS)); // rethrows worker errors
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }
    private void assertOneWinner(List<Integer> statuses) {
        assertEquals(1, statuses.stream().filter(s -> s == 201).count(), statuses.toString());
        assertEquals(THREADS - 1, statuses.stream().filter(s -> s == 409).count(), statuses.toString());
    }

    private Request subscribeRequest(Account a, long customerId, long planId) {
        return () -> post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(customerId))
                .param("planId", String.valueOf(planId));
    }

    private Request json(String url, Map<String, Object> body) {
        return () -> post(url).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private static String tag() { return UUID.randomUUID().toString().substring(0, 8); }

    private Account newAccount() throws Exception {
        String email = tag() + "@test.example";
        MockHttpServletResponse created = send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag(), "adminEmail", email, "password", PASSWORD)).build(), null);
        assertEquals(201, created.getStatus());
        MockHttpServletResponse login = send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)).build(), null);
        return new Account(body(created).get("id").asLong(), body(login).get("token").asText());
    }

    private MockHttpServletResponse customer(Account a, String email) throws Exception {
        return send(json("/api/tenants/" + a.id() + "/customers",
                Map.of("name", "Customer", "email", email)).build(), a.token());
    }

    private long createCustomer(Account a) throws Exception {
        MockHttpServletResponse res = customer(a, tag() + "@cust.example");
        assertEquals(201, res.getStatus());
        return body(res).get("id").asLong();
    }

    private long createPlan(Account a) throws Exception {
        MockHttpServletResponse res = send(json("/api/tenants/" + a.id() + "/plans", Map.of(
                "planName", "Gold", "price", "99.00", "billingCycle", "MONTHLY", "currency", "INR")).build(), a.token());
        assertEquals(201, res.getStatus());
        return body(res).get("id").asLong();
    }

    private MockHttpServletResponse subscribe(Account a, long customerId, long planId) throws Exception {
        return send(subscribeRequest(a, customerId, planId).build(), a.token());
    }

    private JsonNode body(MockHttpServletResponse res) throws Exception {
        return mapper.readTree(res.getContentAsString());
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder builder, String token) throws Exception {
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return mvc.perform(builder).andReturn().getResponse();
    }
}