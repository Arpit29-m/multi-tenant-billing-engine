package com.nitj.billing.scheduler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.config.KafkaTopicConfig;
import com.nitj.billing.event.InvoiceOverdueEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class OverdueAgingTest {

    private static final String PASSWORD = "S3cure-pass-123";

    private record Bill(String tenantKey, long id) {}

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private BillingScheduler scheduler;
    @MockBean private KafkaTemplate<String, InvoiceOverdueEvent> kafkaTemplate;

    @BeforeEach
    void brokerAcceptsEverything() {
        when(kafkaTemplate.send(anyString(), anyString(), any(InvoiceOverdueEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void aDueInvoiceIsMarkedOverdueAndPublishedOnce() throws Exception {
        Bill bill = newBill();
        late(bill, "5 days");
        scheduler.processOverdueAgingBuckets();
        scheduler.processOverdueAgingBuckets();
        assertEquals("OVERDUE", status(bill));
        verifyPublished(bill, 1);
    }

    @Test
    void lessThanADayLateIsStillCurrent() throws Exception {
        Bill bill = newBill();
        late(bill, "2 hours");
        scheduler.processOverdueAgingBuckets();
        assertEquals("PENDING", status(bill));
        verifyPublished(bill, 0);
    }

    @Test
    void anInvoiceNotYetDueIsUntouched() throws Exception {
        Bill bill = newBill();
        jdbc.update("update invoices set due_date = now() + interval '5 days' where id = ?", bill.id());
        scheduler.processOverdueAgingBuckets();
        assertEquals("PENDING", status(bill));
        verifyPublished(bill, 0);
    }
    @Test
    void aPaidInvoiceIsIgnored() throws Exception {
        Bill bill = newBill();
        late(bill, "40 days");
        jdbc.update("update invoices set status = 'PAID' where id = ?", bill.id());
        scheduler.processOverdueAgingBuckets();
        assertEquals("PAID", status(bill));
        verifyPublished(bill, 0);
    }
    @Test
    void eachAgingBucketIsPublishedOnce() throws Exception {
        Bill bill = newBill();
        late(bill, "5 days");
        scheduler.processOverdueAgingBuckets();
        for (String age : new String[]{"45 days", "100 days"}) {
            late(bill, age);
            scheduler.processOverdueAgingBuckets();
            scheduler.processOverdueAgingBuckets();
        }
        verifyPublished(bill, 3);
        assertEquals("BUCKET_90_PLUS", jdbc.queryForObject(
                "select overdue_bucket from invoices where id = ?", String.class, bill.id()));
    }
    @Test
    void aFailedPublishIsRetriedOnTheNextRun() throws Exception {
        Bill bill = newBill();
        late(bill, "5 days");
        when(kafkaTemplate.send(anyString(), eq(bill.tenantKey()), any(InvoiceOverdueEvent.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")),
                        CompletableFuture.completedFuture(null));
        scheduler.processOverdueAgingBuckets();
        assertEquals("PENDING", status(bill));
        scheduler.processOverdueAgingBuckets();
        assertEquals("OVERDUE", status(bill));
        verifyPublished(bill, 2);
    }
    private void late(Bill bill, String age) {
        jdbc.update("update invoices set due_date = now() - cast(? as interval) where id = ?", age, bill.id());
    }

    private String status(Bill bill) {
        return jdbc.queryForObject("select status from invoices where id = ?", String.class, bill.id());
    }

    private void verifyPublished(Bill bill, int times) {
        verify(kafkaTemplate, times(times)).send(eq(KafkaTopicConfig.OVERDUE_INVOICES),
                eq(bill.tenantKey()), any(InvoiceOverdueEvent.class));
    }
    private Bill newBill() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String email = tag + "@test.example";
        MockHttpServletResponse created = send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag, "adminEmail", email, "password", PASSWORD)), null);
        assertEquals(201, created.getStatus());
        long tenantId = body(created).get("id").asLong();
        String token = body(send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)), null)).get("token").asText();
        MockHttpServletResponse customer = send(json("/api/tenants/" + tenantId + "/customers",
                Map.of("name", "Customer", "email", tag + "@cust.example")), token);
        assertEquals(201, customer.getStatus());
        MockHttpServletResponse invoice = send(post("/api/tenants/" + tenantId + "/invoices")
                .param("customerId", body(customer).get("id").asText())
                .param("description", "manual")
                .param("amount", "10.00"), token);
        assertEquals(201, invoice.getStatus());
        return new Bill(String.valueOf(tenantId), body(invoice).get("id").asLong());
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