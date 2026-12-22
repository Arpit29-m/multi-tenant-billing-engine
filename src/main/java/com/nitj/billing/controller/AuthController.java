package com.nitj.billing.controller;

import com.nitj.billing.dto.LoginRequest;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.security.JwtUtil;
import com.nitj.billing.service.TenantService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@SecurityRequirements
@CrossOrigin
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    private JwtUtil jwtUtil;
    @Autowired
    private TenantService tenantService;

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest request) {
        Optional<Tenant> tenant = tenantService.authenticate(request.email(), request.password());
        if (tenant.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid credentials"));
        }
        Tenant t = tenant.get();
        Map<String, Object> response = new HashMap<>();
        response.put("token", jwtUtil.generateToken(t.getId(), t.getAdminEmail()));
        response.put("tokenType", "Bearer");
        response.put("tenantId", t.getId());
        response.put("username", t.getAdminEmail());
        return ResponseEntity.ok(response);
    }
}
