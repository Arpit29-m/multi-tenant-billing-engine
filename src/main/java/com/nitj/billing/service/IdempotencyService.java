package com.nitj.billing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitj.billing.exception.BadRequestException;
import com.nitj.billing.exception.ConflictException;
import com.nitj.billing.model.IdempotencyRecord;
import com.nitj.billing.repository.IdempotencyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.function.Supplier;

@Service
public class IdempotencyService {
    private static final int MAX_KEY_LENGTH = 255;

    public record StoredResponse(int status, String payload) {}

    @Autowired
    private IdempotencyRepository idempotencyRepository;
    @Autowired
    private ObjectMapper objectMapper;
    @Value("${idempotency.ttl:PT24H}")
    private Duration ttl;

    @Transactional
    public StoredResponse execute(Long tenantId, String key, String path, String canonicalRequest,
                                  int successStatus, Supplier<Object> work) {
        if (key.length() > MAX_KEY_LENGTH) {
            throw new BadRequestException("Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters.");
        }
        String hash = sha256(canonicalRequest);
        LocalDateTime now = LocalDateTime.now();
        idempotencyRepository.deleteExpired(tenantId, key, now);
        boolean claimed = idempotencyRepository.claim(tenantId, key, path, hash, now, now.plus(ttl)) == 1;
        IdempotencyRecord record = idempotencyRepository.findByTenantIdAndIdempotencyKey(tenantId, key)
                .orElseThrow(() -> new IllegalStateException("Idempotency record disappeared"));

        if (!claimed) {
            if (!record.getRequestPath().equals(path) || !record.getRequestHash().equals(hash)) {
                throw new ConflictException("Idempotency-Key was already used for a different request.");
            }
            return new StoredResponse(record.getResponseStatus(), record.getResponsePayload());
        }
        String payload = toJson(work.get());
        record.complete(successStatus, payload);
        return new StoredResponse(successStatus, payload);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise response", e);
        }
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}