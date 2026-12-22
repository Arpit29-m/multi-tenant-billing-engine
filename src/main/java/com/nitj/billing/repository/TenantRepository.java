package com.nitj.billing.repository;

import com.nitj.billing.model.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, Long> {
    boolean existsByCompanyNameIgnoreCase(String companyName);
    boolean existsByAdminEmailIgnoreCase(String email);
    Optional<Tenant> findByAdminEmailIgnoreCase(String email);
}