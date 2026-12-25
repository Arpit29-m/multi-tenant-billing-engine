package com.nitj.billing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class RequestValidationTest {

    private static final String PASSWORD = "S3cure-pass-123";

    private record Account(long id, String token) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @SpyBean private CustomerService customerService;

    @Test
    void negativeInvoiceAmountIs400AndNothingSaved() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        assertEquals(400, invoice(a, customer, "-5.00").getStatus());
        assertEquals(0, invoiceCount(a));
    }

    @Test
    void zeroInvoiceAmountIs400() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        assertEquals(400, invoice(a, customer, "0").getStatus());
        assertEquals(0, invoiceCount(a));
    }

    @Test
    void negativeUsageQuantityIs400() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        assertEquals(201, subscribe(a, customer, createPlan(a)).getStatus());
        assertEquals(400, usage(a, customer, "-10").getStatus());
    }

    @Test
    void negativePlanPriceIs400() throws Exception {
        Account a = newAccount();
        assertEquals(400, plan(a, "-1.00").getStatus());
    }

    @Test
    void blankNameOrBadEmailIs400() throws Exception {
        Account a = newAccount();
        assertEquals(400, customer(a, " ", tag() + "@cust.example").getStatus());
        assertEquals(400, customer(a, "Name", "not-an-email").getStatus());
    }

    @Test
    void unknownCustomerIs404() throws Exception {
        Account a = newAccount();
        assertEquals(404, invoice(a, 999_999_999L, "10.00").getStatus());
    }

    @Test
    void duplicateCustomerEmailIs409() throws Exception {
        Account a = newAccount();
        String email = tag() + "@cust.example";
        assertEquals(201, customer(a, "First", email).getStatus());
        assertEquals(409, customer(a, "Second", email).getStatus());
    }

    @Test
    void secondActiveSubscriptionIs409() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        long plan = createPlan(a);
        assertEquals(201, subscribe(a, customer, plan).getStatus());
        assertEquals(409, subscribe(a, customer, plan).getStatus());
    }

    @Test
    void usageWithoutSubscriptionIs404() throws Exception {
        Account a = newAccount();
        assertEquals(404, usage(a, createCustomer(a), "1").getStatus());
    }

    @Test
    void foreignOriginGetsNoCorsHeader() throws Exception {
        MockHttpServletResponse res = send(options("/api/auth/login")
                .header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST"), null);
        assertNull(res.getHeader("Access-Control-Allow-Origin"));
    }

    @Test
    void malformedJsonIs400WithoutInternals() throws Exception {
        Account a = newAccount();
        MockHttpServletResponse res = send(post("/api/tenants/" + a.id() + "/customers")
                .contentType(MediaType.APPLICATION_JSON).content("{not json"), a.token());
        assertEquals(400, res.getStatus());
        assertFalse(res.getContentAsString().contains("JSON parse"), res.getContentAsString());
        assertFalse(res.getContentAsString().contains("com.nitj"), res.getContentAsString());
    }

    @Test
    void unexpectedErrorIs500WithoutRawMessage() throws Exception {
        Account a = newAccount();
        doThrow(new IllegalStateException("secret-internal-detail"))
                .when(customerService).getCustomersByTenant(anyLong());
        MockHttpServletResponse res = send(get("/api/tenants/" + a.id() + "/customers"), a.token());
        assertEquals(500, res.getStatus());
        assertFalse(res.getContentAsString().contains("secret-internal-detail"));
    }

    @Test
    void missingParameterIs400() throws Exception {
        Account a = newAccount();
        assertEquals(400, send(post("/api/tenants/" + a.id() + "/invoices")
                .param("description", "no customer").param("amount", "10"), a.token()).getStatus());
    }

    @Test
    void validRequestsStillSucceed() throws Exception {
        Account a = newAccount();
        long customer = createCustomer(a);
        assertEquals(201, invoice(a, customer, "10.50").getStatus());
        assertEquals(201, subscribe(a, customer, createPlan(a)).getStatus());
        assertEquals(201, usage(a, customer, "0.5").getStatus());
    }
    private static String tag() { return UUID.randomUUID().toString().substring(0, 8); }

    private Account newAccount() throws Exception {
        String email = tag() + "@test.example";
        MockHttpServletResponse created = send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag(), "adminEmail", email, "password", PASSWORD)), null);
        assertEquals(201, created.getStatus());
        MockHttpServletResponse login = send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)), null);
        assertEquals(200, login.getStatus());
        return new Account(body(created).get("id").asLong(), body(login).get("token").asText());
    }

    private MockHttpServletResponse customer(Account a, String name, String email) throws Exception {
        return send(json("/api/tenants/" + a.id() + "/customers",
                Map.of("name", name, "email", email)), a.token());
    }

    private long createCustomer(Account a) throws Exception {
        MockHttpServletResponse res = customer(a, "Customer", tag() + "@cust.example");
        assertEquals(201, res.getStatus());
        return body(res).get("id").asLong();
    }

    private MockHttpServletResponse plan(Account a, String price) throws Exception {
        return send(json("/api/tenants/" + a.id() + "/plans", Map.of(
                "planName", "Gold", "price", price, "billingCycle", "MONTHLY", "currency", "INR")), a.token());
    }

    private long createPlan(Account a) throws Exception {
        MockHttpServletResponse res = plan(a, "99.00");
        assertEquals(201, res.getStatus());
        return body(res).get("id").asLong();
    }

    private MockHttpServletResponse invoice(Account a, long customerId, String amount) throws Exception {
        return send(post("/api/tenants/" + a.id() + "/invoices")
                .param("customerId", String.valueOf(customerId))
                .param("description", "manual")
                .param("amount", amount), a.token());
    }

    private MockHttpServletResponse subscribe(Account a, long customerId, long planId) throws Exception {
        return send(post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(customerId))
                .param("planId", String.valueOf(planId)), a.token());
    }

    private MockHttpServletResponse usage(Account a, long customerId, String quantity) throws Exception {
        return send(post("/api/tenants/" + a.id() + "/usage/events")
                .param("customerId", String.valueOf(customerId))
                .param("metricName", "API_CALLS")
                .param("quantity", quantity), a.token());
    }

    private int invoiceCount(Account a) throws Exception {
        return body(send(get("/api/tenants/" + a.id() + "/invoices"), a.token())).size();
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
