package com.nitj.billing.repository;

import com.nitj.billing.model.Plan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlanRepository extends JpaRepository<Plan, Long> {
    List<Plan> findByTenantId(Long tenantId);
    Optional<Plan> findByIdAndTenantId(Long id, Long tenantId);
}
