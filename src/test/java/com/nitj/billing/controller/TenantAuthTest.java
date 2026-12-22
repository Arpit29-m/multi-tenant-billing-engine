package com.nitj.billing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
@AutoConfigureMockMvc
class TenantAuthTest {

    private static final String PASSWORD = "S3cure-pass-123";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private TenantRepository tenantRepository;

    @Test
    void onboardNeedsNoTokenAndNeverReturnsPassword() throws Exception {
        String tag = tag();
        MockHttpServletResponse res = post("/api/tenants/onboard", onboardBody(tag, PASSWORD));
        assertEquals(201, res.getStatus());
        String body = res.getContentAsString();
        assertTrue(mapper.readTree(body).hasNonNull("id"));
        assertFalse(body.toLowerCase().contains("password"), "password field leaked");
        assertFalse(body.contains("$2"), "bcrypt hash leaked");
    }

    @Test
    void loginWithCorrectPasswordReturnsToken() throws Exception {
        String tag = tag();
        long id = onboard(tag, PASSWORD);
        MockHttpServletResponse res = post("/api/auth/login", loginBody(tag, PASSWORD));
        assertEquals(200, res.getStatus());
        JsonNode json = mapper.readTree(res.getContentAsString());
        assertTrue(json.hasNonNull("token"));
        assertEquals(id, json.get("tenantId").asLong());
    }

    @Test
    void loginWithWrongPasswordIs401() throws Exception {
        String tag = tag();
        onboard(tag, PASSWORD);
        assertEquals(401, post("/api/auth/login", loginBody(tag, "wrong-password-1")).getStatus());
    }

    @Test
    void loginWithoutPasswordIs401() throws Exception {
        String tag = tag();
        onboard(tag, PASSWORD);
        Map<String, Object> body = loginBody(tag, null);
        assertEquals(401, post("/api/auth/login", body).getStatus());
    }

    @Test
    void loginForUnknownEmailIs401() throws Exception {
        assertEquals(401, post("/api/auth/login", loginBody(tag(), PASSWORD)).getStatus());
    }

    @Test
    void legacyTenantWithoutPasswordCannotLogIn() throws Exception {
        String tag = tag();
        Tenant legacy = new Tenant();
        legacy.setCompanyName("Co-" + tag);
        legacy.setAdminEmail(tag + "@test.example");
        tenantRepository.save(legacy);
        assertEquals(401, post("/api/auth/login", loginBody(tag, PASSWORD)).getStatus());
    }

    @Test
    void clientSuppliedIdCannotOverwriteAnotherTenant() throws Exception {
        String victimTag = tag();
        long victimId = onboard(victimTag, PASSWORD);

        Map<String, Object> attack = onboardBody(tag(), PASSWORD);
        attack.put("id", victimId);
        MockHttpServletResponse res = post("/api/tenants/onboard", attack);

        assertEquals(201, res.getStatus());
        assertNotEquals(victimId, mapper.readTree(res.getContentAsString()).get("id").asLong());
        assertEquals("Co-" + victimTag,
                tenantRepository.findById(victimId).orElseThrow().getCompanyName());
    }

    @Test
    void onboardRejectsMissingOrShortPassword() throws Exception {
        assertEquals(400, post("/api/tenants/onboard", onboardBody(tag(), null)).getStatus());
        assertEquals(400, post("/api/tenants/onboard", onboardBody(tag(), "short")).getStatus());
    }

    // ---- helpers ----
    private static String tag() { return UUID.randomUUID().toString().substring(0, 8); }

    private Map<String, Object> onboardBody(String tag, String password) {
        Map<String, Object> body = new HashMap<>();
        body.put("companyName", "Co-" + tag);
        body.put("adminEmail", tag + "@test.example");
        if (password != null) body.put("password", password);
        return body;
    }

    private Map<String, Object> loginBody(String tag, String password) {
        Map<String, Object> body = new HashMap<>();
        body.put("email", tag + "@test.example");
        if (password != null) body.put("password", password);
        return body;
    }

    private long onboard(String tag, String password) throws Exception {
        MockHttpServletResponse res = post("/api/tenants/onboard", onboardBody(tag, password));
        assertEquals(201, res.getStatus(), "setup onboarding failed");
        return mapper.readTree(res.getContentAsString()).get("id").asLong();
    }

    private MockHttpServletResponse post(String url, Map<String, Object> body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body)))
                .andReturn().getResponse();
    }
}
