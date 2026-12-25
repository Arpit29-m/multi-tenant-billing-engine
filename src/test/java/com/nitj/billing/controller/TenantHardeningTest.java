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

import java.util.HashMap;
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
class TenantHardeningTest {
    private static final String PASSWORD = "S3cure-pass-123";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Test
    void duplicateCompanyNameIsRejectedWithCleanMessage() throws Exception {
        String company = "Acme-" + tag();
        assertEquals(201, onboard(company, tag() + "@one.example").getStatus());
        MockHttpServletResponse second = onboard(company, tag() + "@two.example");
        assertEquals(409, second.getStatus());
        String body = second.getContentAsString().toLowerCase();
        assertTrue(body.contains("already registered"), body);
        assertFalse(body.contains("constraint") || body.contains("sql") || body.contains("duplicate key"), body);
    }
    @Test
    void duplicateCompanyNameIgnoringCaseIsRejected() throws Exception {
        String company = "Acme-" + tag();
        assertEquals(201, onboard(company, tag() + "@one.example").getStatus());
        assertEquals(409, onboard(company.toUpperCase(), tag() + "@two.example").getStatus());
    }
    @Test
    void missingTokenIs401() throws Exception {
        assertEquals(401, mvc.perform(get("/api/tenants/1/customers")).andReturn().getResponse().getStatus());
    }
    @Test
    void garbageTokenIs401() throws Exception {
        assertEquals(401, mvc.perform(get("/api/tenants/1/customers")
                .header("Authorization", "Bearer abc.def.ghi")).andReturn().getResponse().getStatus());
    }
    @Test
    void validTokenForAnotherTenantIsStill403() throws Exception {
        String tokenA = tokenFor(onboardOk());
        long otherTenant = idOf(onboardOk());
        assertEquals(403, mvc.perform(get("/api/tenants/" + otherTenant + "/customers")
                .header("Authorization", "Bearer " + tokenA)).andReturn().getResponse().getStatus());
    }
    @Test
    void publicEndpointsDeclareNoSecurityInSwagger() throws Exception {
        JsonNode docs = apiDocs();
        for (String pointer : new String[]{"/paths/~1api~1auth~1login/post", "/paths/~1api~1tenants~1onboard/post"}) {
            JsonNode op = docs.at(pointer);
            assertFalse(op.isMissingNode(), pointer + " missing from api-docs");
            assertTrue(op.has("security") && op.get("security").isEmpty(), pointer + " still inherits bearerAuth");
        }
    }

    @Test
    void protectedEndpointsStillRequireBearerInSwagger() throws Exception {
        JsonNode docs = apiDocs();
        JsonNode op = docs.at("/paths/~1api~1tenants~1{tenantId}~1customers/get");
        assertFalse(op.isMissingNode());
        assertFalse(op.has("security") && op.get("security").isEmpty(), "protected op must not opt out");
        assertTrue(docs.toString().contains("bearerAuth"));
    }
    private static String tag() { return UUID.randomUUID().toString().substring(0, 8); }

    private MockHttpServletResponse onboard(String company, String email) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("companyName", company);
        body.put("adminEmail", email);
        body.put("password", PASSWORD);
        return mvc.perform(post("/api/tenants/onboard").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body))).andReturn().getResponse();
    }
    private MockHttpServletResponse onboardOk() throws Exception {
        MockHttpServletResponse res = onboard("Co-" + tag(), tag() + "@ok.example");
        assertEquals(201, res.getStatus());
        return res;
    }
    private long idOf(MockHttpServletResponse onboarded) throws Exception {
        return mapper.readTree(onboarded.getContentAsString()).get("id").asLong();
    }
    private String tokenFor(MockHttpServletResponse onboarded) throws Exception {
        String email = mapper.readTree(onboarded.getContentAsString()).get("adminEmail").asText();
        Map<String, Object> login = new HashMap<>();
        login.put("email", email);
        login.put("password", PASSWORD);
        MockHttpServletResponse res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(login))).andReturn().getResponse();
        assertEquals(200, res.getStatus());
        return mapper.readTree(res.getContentAsString()).get("token").asText();
    }
    private JsonNode apiDocs() throws Exception {
        MockHttpServletResponse res = mvc.perform(get("/v3/api-docs")).andReturn().getResponse();
        assertEquals(200, res.getStatus());
        return mapper.readTree(res.getContentAsString());
    }
}
