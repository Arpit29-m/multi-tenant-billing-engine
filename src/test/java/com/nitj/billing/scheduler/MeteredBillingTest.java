package com.nitj.billing.scheduler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class MeteredBillingTest {

    private static final String PASSWORD = "S3cure-pass-123";

    private record Account(long id, String token) {}
    private record Contract(Account account, long customerId, long subscriptionId) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private BillingScheduler scheduler;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void cancelTestSubscriptions() {
        created.forEach(id -> jdbc.update("update subscriptions set status = 'CANCELLED' where id = ?", id));
        created.clear();
    }

    @Test
    void aSecondMetricIsBilledAtThePlanRate() throws Exception {
        Contract c = contract(Map.of("STORAGE_GB", "2.50"));
        use(c, "STORAGE_GB", "4");
        use(c, "API_CALLS", "10");
        bill(c);
        assertMoney("111.00", total(c));
        assertEquals(3, lineCount(c));
    }

    @Test
    void aPlanRateOverridesTheDefault() throws Exception {
        Contract c = contract(Map.of("API_CALLS", "0.25"));
        use(c, "API_CALLS", "10");
        bill(c);
        assertMoney("102.50", total(c));
    }

    @Test
    void linesAddUpToTheTotalAtFourDecimals() throws Exception {
        Contract c = contract(Map.of("API_CALLS", "0.0125"));
        use(c, "API_CALLS", "3");
        bill(c);
        assertMoney("100.0375", total(c));
        assertMoney("100.0375", jdbc.queryForObject(
                "select sum(li.amount) from invoice_line_items li join invoices i on li.invoice_id = i.id " +
                        "where i.customer_id = ?", BigDecimal.class, c.customerId()));
    }

    @Test
    void aPlanWithoutRatesKeepsTheDefault() throws Exception {
        Contract c = contract(Map.of());
        use(c, "API_CALLS", "10");
        bill(c);
        assertMoney("101.00", total(c));
    }

    @Test
    void usageForAMetricWithoutARateIs400() throws Exception {
        Contract c = contract(Map.of());
        assertEquals(400, usage(c, "UNPRICED", "1").getStatus());
    }

    @Test
    void aNegativeRateIs400() throws Exception {
        assertEquals(400, plan(newAccount(), Map.of("API_CALLS", "-0.10")).getStatus());
    }
    private void use(Contract c, String metric, String quantity) throws Exception {
        MockHttpServletResponse res = usage(c, metric, quantity);
        assertEquals(201, res.getStatus());
        jdbc.update("update usage_events set \"timestamp\" = \"timestamp\" - interval '10 days' where id = ?",
                body(res).get("id").asLong());
    }

    private void bill(Contract c) {
        scheduler.processDailySubscriptionBilling();
    }

    private BigDecimal total(Contract c) {
        return jdbc.queryForObject("select total_amount from invoices where customer_id = ?",
                BigDecimal.class, c.customerId());
    }

    private int lineCount(Contract c) {
        return jdbc.queryForObject("select count(*) from invoice_line_items li join invoices i " +
                "on li.invoice_id = i.id where i.customer_id = ?", Integer.class, c.customerId());
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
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

    private Contract contract(Map<String, String> rates) throws Exception {
        Account a = newAccount();
        MockHttpServletResponse customer = send(json("/api/tenants/" + a.id() + "/customers",
                Map.of("name", "Customer", "email", tag() + "@cust.example")), a.token());
        assertEquals(201, customer.getStatus());
        long customerId = body(customer).get("id").asLong();
        MockHttpServletResponse plan = plan(a, rates);
        assertEquals(201, plan.getStatus());
        MockHttpServletResponse sub = send(post("/api/tenants/" + a.id() + "/subscriptions")
                .param("customerId", String.valueOf(customerId))
                .param("planId", body(plan).get("id").asText()), a.token());
        assertEquals(201, sub.getStatus());
        long subscriptionId = body(sub).get("id").asLong();
        created.add(subscriptionId);
        jdbc.update("update subscriptions set start_date = start_date - interval '35 days', " +
                "next_billing_date = next_billing_date - interval '35 days' where id = ?", subscriptionId);
        return new Contract(a, customerId, subscriptionId);
    }

    private MockHttpServletResponse plan(Account a, Map<String, String> rates) throws Exception {
        return send(json("/api/tenants/" + a.id() + "/plans", Map.of(
                "planName", "Gold", "price", "100.00", "billingCycle", "MONTHLY",
                "currency", "INR", "metricRates", rates)), a.token());
    }

    private MockHttpServletResponse usage(Contract c, String metric, String quantity) throws Exception {
        return send(post("/api/tenants/" + c.account().id() + "/usage/events")
                .param("customerId", String.valueOf(c.customerId()))
                .param("metricName", metric)
                .param("quantity", quantity), c.account().token());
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