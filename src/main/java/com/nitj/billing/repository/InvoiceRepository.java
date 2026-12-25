package com.nitj.billing.repository;

import com.nitj.billing.model.Invoice;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice,Long> {
    List<Invoice> findByTenantId(Long tenantId);
    List<Invoice> findByCustomerId(Long customerId);
    @Query("select max(i.periodEnd) from Invoice i where i.subscriptionId = :subscriptionId")
    Optional<LocalDateTime> findLastPeriodEnd(@Param("subscriptionId") Long subscriptionId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id and i.tenant.id = :tenantId")
    Optional<Invoice> findForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
    @Query("select i.id from Invoice i where i.status in :statuses and i.dueDate <= :cutoff " +
            "and (i.overdueBucket is null or i.overdueBucket <> :last) order by i.id")
    List<Long> findAgingCandidates(@Param("statuses") List<com.nitj.billing.enums.InvoiceStatus> statuses,
                                   @Param("cutoff") LocalDateTime cutoff,
                                   @Param("last") com.nitj.billing.enums.AgingBucket last);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findByIdForUpdate(@Param("id") Long id);
}
