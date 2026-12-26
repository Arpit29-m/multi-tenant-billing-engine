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
class InvoiceJsonTest {

    private static final String PASSWORD = "S3cure-pass-123";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    @Test
    void invoiceListHasIsoDatesAndNoPasswordHash() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String email = tag + "@test.example";
        long tenantId = body(send(json("/api/tenants/onboard",
                Map.of("companyName", "Co-" + tag, "adminEmail", email, "password", PASSWORD)), null))
                .get("id").asLong();
        String token = body(send(json("/api/auth/login",
                Map.of("email", email, "password", PASSWORD)), null)).get("token").asText();
        String customerId = body(send(json("/api/tenants/" + tenantId + "/customers",
                Map.of("name", "Customer", "email", tag + "@cust.example")), token)).get("id").asText();
        assertEquals(201, send(post("/api/tenants/" + tenantId + "/invoices")
                .param("customerId", customerId)
                .param("description", "manual")
                .param("amount", "10.00"), token).getStatus());

        MockHttpServletResponse res = send(get("/api/tenants/" + tenantId + "/invoices"), token);

        assertEquals(200, res.getStatus());
        assertFalse(res.getContentAsString().contains("passwordHash"), res.getContentAsString());
        assertTrue(body(res).get(0).path("issueDate").isTextual(), res.getContentAsString());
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