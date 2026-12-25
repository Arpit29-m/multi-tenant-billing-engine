package com.nitj.billing.repository;

import com.nitj.billing.model.Subscription;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription,Long> {
    List<Subscription> findByTenantId(Long tenantId);
    Optional<Subscription> findByCustomerIdAndStatus(Long customerId, com.nitj.billing.enums.SubscriptionStatus status);
    Optional<Subscription> findByTenantIdAndCustomerIdAndStatus(
            Long tenantId, Long customerId, com.nitj.billing.enums.SubscriptionStatus status);

    @Query("select s.id from Subscription s where s.status = :status and s.nextBillingDate <= :now order by s.id")
    List<Long> findDueIds(@Param("status") com.nitj.billing.enums.SubscriptionStatus status,
                          @Param("now") LocalDateTime now);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subscription s where s.id = :id")
    Optional<Subscription> findByIdForUpdate(@Param("id") Long id);
}
