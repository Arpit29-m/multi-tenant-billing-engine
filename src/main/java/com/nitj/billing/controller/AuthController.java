package com.nitj.billing.controller;

import com.nitj.billing.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    private JwtUtil jwtUtil;
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(
            @RequestParam Long tenantId,
            @RequestParam String username){
        String token=jwtUtil.generateToken(tenantId, username);
        Map<String,Object> response=new HashMap<>();
        response.put("token",token);
        response.put("tokenType","Bearer");
        response.put("tenantId",tenantId);
        response.put("username",username);
         return ResponseEntity.ok(response);
    }
}
