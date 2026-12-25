package com.nitj.billing.repository;

import com.nitj.billing.model.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByTenantIdAndIdempotencyKey(Long tenantId, String idempotencyKey);
    @Modifying
    @Query(value = """
            INSERT INTO idempotency_keys
                (tenant_id, idempotency_key, request_path, request_hash, created_at, expires_at)
            VALUES (:tenantId, :key, :path, :hash, :createdAt, :expiresAt)
            ON CONFLICT (tenant_id, idempotency_key) DO NOTHING
            """, nativeQuery = true)
    int claim(@Param("tenantId") Long tenantId, @Param("key") String key, @Param("path") String path,
              @Param("hash") String hash, @Param("createdAt") LocalDateTime createdAt,
              @Param("expiresAt") LocalDateTime expiresAt);

    @Modifying
    @Query("delete from IdempotencyRecord r where r.tenantId = :tenantId " +
            "and r.idempotencyKey = :key and r.expiresAt < :now")
    int deleteExpired(@Param("tenantId") Long tenantId, @Param("key") String key, @Param("now") LocalDateTime now);
}
