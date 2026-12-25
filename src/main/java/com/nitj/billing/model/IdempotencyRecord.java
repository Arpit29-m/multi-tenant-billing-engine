package com.nitj.billing.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "idempotency_keys", uniqueConstraints =
@UniqueConstraint(name = "uk_idempotency_tenant_key", columnNames = {"tenant_id", "idempotency_key"}))
public class IdempotencyRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private Long tenantId;
    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private String idempotencyKey;
    @Column(name = "request_path", nullable = false, updatable = false)
    private String requestPath;
    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;
    @Column(name = "response_payload", columnDefinition = "TEXT")
    private String responsePayload;
    @Column(name = "response_status")
    private Integer responseStatus;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    public String getRequestPath() { return requestPath; }
    public String getRequestHash() { return requestHash; }
    public String getResponsePayload() { return responsePayload; }
    public Integer getResponseStatus() { return responseStatus; }

    public void complete(int status, String payload) {
        this.responseStatus = status;
        this.responsePayload = payload;
    }
}