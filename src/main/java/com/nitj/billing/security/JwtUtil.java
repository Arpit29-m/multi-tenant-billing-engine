package com.nitj.billing.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Component
public class JwtUtil {
    private final static String SECRET_JWT_KEY="billing_engine_super_secret_jwt_signing_key_2026";
    private final Key key= Keys.hmacShaKeyFor(SECRET_JWT_KEY.getBytes());
    private static final long EXPIRATION_TIME=1000*60*60*24;
    public String generateToken(Long tenantId,String username){
        Map<String,Object> claims=new HashMap<>();
        claims.put("tenantId",tenantId);
        return Jwts.builder().setClaims(claims)
                .setSubject(username).setIssuedAt(new Date(System.currentTimeMillis()+EXPIRATION_TIME))
                .signWith(key, SignatureAlgorithm.HS256).compact();
    }
    public Claims extractAllClaims(String token){
        return Jwts.parserBuilder().setSigningKey(key)
                .build().parseClaimsJws(token).getBody();
    }
    public Long extractTenantId(String token){
        Claims claims=extractAllClaims(token);
        Object tenantIdObj=claims.get("tenantId");
        if(tenantIdObj instanceof Integer){
            return ((Integer) tenantIdObj).longValue();
        }else if(tenantIdObj instanceof Long){
            return (Long) tenantIdObj;
        }
        return Long.parseLong(tenantIdObj.toString());
    }
    public String extractUsername(String token) {
        return extractAllClaims(token).getSubject();
    }

    public boolean isTokenExpired(String token) {
        return extractAllClaims(token).getExpiration().before(new Date());
    }

    public boolean validateToken(String token) {
        return !isTokenExpired(token);
    }
}
