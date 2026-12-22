package com.nitj.billing.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtSecurityTest {

    private static final String SECRET = "unit-test-secret-at-least-32-bytes-long-000";
    // The leaked key from Git history; tokens signed with it must be rejected
    private static final String OLD_SECRET = "billing_engine_super_secret_jwt_signing_key_2026";

    private AnnotationConfigApplicationContext context;
    private JwtUtil jwtUtil;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        // A tiny Spring context, so this compiles both before and after the fix
        context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("test", Map.of("jwt.secret", SECRET)));
        context.register(JwtUtil.class, JwtAuthenticationFilter.class);
        context.refresh();
        jwtUtil = context.getBean(JwtUtil.class);
        filter = context.getBean(JwtAuthenticationFilter.class);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void issuedTokenHasExpiry() {
        Claims claims = jwtUtil.extractAllClaims(jwtUtil.generateToken(1L, "arpit"));
        assertNotNull(claims.getExpiration());
        assertTrue(claims.getExpiration().after(new Date()));
        assertFalse(claims.getIssuedAt().after(new Date()));
    }

    @Test
    void validTokenAuthenticates() throws Exception {
        run("Bearer " + jwtUtil.generateToken(1L, "arpit"));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void bareBearerHeaderDoesNotCrash() throws Exception {
        assertRejected("Bearer");
    }

    @Test
    void tokenSignedWithLeakedSecretIsRejected() throws Exception {
        assertRejected("Bearer " + sign(token().setExpiration(inSeconds(3600)), OLD_SECRET));
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        assertRejected("Bearer " + sign(token().setExpiration(inSeconds(-60)), SECRET));
    }

    @Test
    void tokenWithoutExpiryIsRejected() throws Exception {
        assertRejected("Bearer " + sign(token(), SECRET));
    }

    @Test
    void tokenWithoutTenantIsRejected() throws Exception {
        JwtBuilder noTenant = Jwts.builder().setSubject("arpit").setExpiration(inSeconds(3600));
        assertRejected("Bearer " + sign(noTenant, SECRET));
    }

    private MockFilterChain run(String header) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", header);
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }

    private void assertRejected(String header) throws Exception {
        MockFilterChain chain = run(header);
        assertNotNull(chain.getRequest(), "filter must pass the request on");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    private static JwtBuilder token() {
        return Jwts.builder().setSubject("arpit").claim("tenantId", 1L);
    }

    private static Date inSeconds(long seconds) {
        return Date.from(Instant.now().plusSeconds(seconds));
    }

    private static String sign(JwtBuilder builder, String secret) {
        return builder.signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)),
                SignatureAlgorithm.HS256).compact();
    }
}