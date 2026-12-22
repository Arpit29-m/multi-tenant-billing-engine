package com.nitj.billing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class TenantIsolationTest {

    private static final String PASSWORD = "S3cure-pass-123";

    private record Account(long id, String token) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        Account a = newAccount();
        int status = send(get("/api/tenants/" + a.id() + "/customers"), null).getStatus();
        assertTrue(status == 401 || status == 403, "status was " + status);
    }

    @Test
    void tenantATokenCannotReadTenantBResources() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        createCustomer(b, "B customer");
        for (String resource : List.of("customers", "plans", "subscriptions", "invoices")) {
            assertEquals(403, send(get("/api/tenants/" + b.id() + "/" + resource), a.token()).getStatus(), resource);
        }
    }

    @Test
    void tenantATokenCannotWriteIntoTenantB() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        MockHttpServletResponse res = send(
                jsonPost("/api/tenants/" + b.id() + "/customers", customerBody("intruder")), a.token());
        assertEquals(403, res.getStatus());
        assertEquals(0, listSize(b, "customers"));
    }

    @Test
    void clientSuppliedIdCannotOverwriteAnotherTenantsCustomer() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        long victim = createCustomer(b, "Victim Original");

        Map<String, Object> attack = customerBody("HACKED");
        attack.put("id", victim);
        MockHttpServletResponse res = send(jsonPost("/api/tenants/" + a.id() + "/customers", attack), a.token());

        assertEquals(201, res.getStatus());
        assertNotEquals(victim, mapper.readTree(res.getContentAsString()).get("id").asLong());
        JsonNode bList = mapper.readTree(send(get("/api/tenants/" + b.id() + "/customers"), b.token()).getContentAsString());
        assertEquals(1, bList.size(), "victim customer disappeared from tenant B");
        assertEquals("Victim Original", bList.get(0).get("name").asText());
    }

    @Test
    void cannotSubscribeUsingAnotherTenantsCustomer() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        long bCustomer = createCustomer(b, "B customer");
        long aPlan = createPlan(a);

        MockHttpServletResponse res = send(post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(bCustomer))
                .param("planId", String.valueOf(aPlan)), a.token());

        assertTrue(res.getStatus() >= 400 && res.getStatus() < 500, "status was " + res.getStatus());
        assertEquals(0, listSize(a, "subscriptions"));
    }

    @Test
    void cannotSubscribeUsingAnotherTenantsPlan() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        long aCustomer = createCustomer(a, "A customer");
        long bPlan = createPlan(b);

        MockHttpServletResponse res = send(post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(aCustomer))
                .param("planId", String.valueOf(bPlan)), a.token());

        assertTrue(res.getStatus() >= 400 && res.getStatus() < 500, "status was " + res.getStatus());
        assertEquals(0, listSize(a, "subscriptions"));
    }

    @Test
    void cannotInvoiceAnotherTenantsCustomer() throws Exception {
        Account a = newAccount();
        Account b = newAccount();
        long bCustomer = createCustomer(b, "B customer");

        MockHttpServletResponse res = send(post("/api/tenants/" + a.id() + "/invoices")
                .param("customerId", String.valueOf(bCustomer))
                .param("description", "stolen")
                .param("amount", "10.00"), a.token());

        assertTrue(res.getStatus() >= 400 && res.getStatus() < 500, "status was " + res.getStatus());
        assertEquals(0, listSize(a, "invoices"));
    }

    @Test
    void tenantCanUseItsOwnResources() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a, "A customer");
        long plan = createPlan(a);

        assertEquals(201, send(post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(customer))
                .param("planId", String.valueOf(plan)), a.token()).getStatus());
        assertEquals(201, send(post("/api/tenants/" + a.id() + "/invoices")
                .param("customerId", String.valueOf(customer))
                .param("description", "manual")
                .param("amount", "10.00"), a.token()).getStatus());
        assertEquals(1, listSize(a, "subscriptions"));
        assertEquals(1, listSize(a, "invoices"));
    }
    private Account newAccount() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> onboard = new HashMap<>();
        onboard.put("companyName", "Co-" + tag);
        onboard.put("adminEmail", tag + "@test.example");
        onboard.put("password", PASSWORD);
        MockHttpServletResponse created = send(jsonPost("/api/tenants/onboard", onboard), null);
        assertEquals(201, created.getStatus(), "onboarding failed");
        long id = mapper.readTree(created.getContentAsString()).get("id").asLong();

        Map<String, Object> login = new HashMap<>();
        login.put("email", tag + "@test.example");
        login.put("password", PASSWORD);
        MockHttpServletResponse res = send(jsonPost("/api/auth/login", login), null);
        assertEquals(200, res.getStatus(), "login failed");
        return new Account(id, mapper.readTree(res.getContentAsString()).get("token").asText());
    }

    private Map<String, Object> customerBody(String name) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("email", UUID.randomUUID().toString().substring(0, 8) + "@cust.example");
        return body;
    }

    private long createCustomer(Account owner, String name) throws Exception {
        MockHttpServletResponse res = send(
                jsonPost("/api/tenants/" + owner.id() + "/customers", customerBody(name)), owner.token());
        assertEquals(201, res.getStatus(), "customer setup failed");
        return mapper.readTree(res.getContentAsString()).get("id").asLong();
    }

    private long createPlan(Account owner) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("planName", "Gold");
        body.put("price", new BigDecimal("99.00"));
        body.put("billingCycle", "MONTHLY");
        body.put("currency", "INR");
        MockHttpServletResponse res = send(
                jsonPost("/api/tenants/" + owner.id() + "/plans", body), owner.token());
        assertEquals(201, res.getStatus(), "plan setup failed");
        return mapper.readTree(res.getContentAsString()).get("id").asLong();
    }

    private int listSize(Account owner, String resource) throws Exception {
        MockHttpServletResponse res = send(get("/api/tenants/" + owner.id() + "/" + resource), owner.token());
        assertEquals(200, res.getStatus());
        return mapper.readTree(res.getContentAsString()).size();
    }

    private MockHttpServletRequestBuilder jsonPost(String url, Map<String, Object> body) throws Exception {
        return post(url).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder builder, String token) throws Exception {
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return mvc.perform(builder).andReturn().getResponse();
    }
}
