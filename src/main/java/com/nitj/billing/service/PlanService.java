package com.nitj.billing.service;

import com.nitj.billing.dto.PlanCreateRequest;
import com.nitj.billing.exception.BadRequestException;
import com.nitj.billing.exception.NotFoundException;
import com.nitj.billing.model.Plan;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.PlanRepository;
import com.nitj.billing.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PlanService {
    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private TenantRepository tenantRepository;

    public Plan createPlan(Long tenantId, PlanCreateRequest request) {
        if (request == null || request.planName() == null || request.planName().isBlank()
                || request.price() == null || request.billingCycle() == null
                || request.currency() == null || request.currency().isBlank()) {
            throw new BadRequestException("Plan name, price, billing cycle and currency are required.");
        }
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new NotFoundException("Cannot create plan. Tenant with ID " + tenantId + " not found."));
        Plan plan = new Plan();
        plan.setPlanName(request.planName().trim());
        plan.setPrice(request.price());
        plan.setBillingCycle(request.billingCycle());
        plan.setCurrency(request.currency().trim());
        plan.setTenant(tenant);
        if (request.metricRates() != null) {
            request.metricRates().forEach((metric, rate) -> plan.getMetricRates().put(metric.trim(), rate));
        }
        return planRepository.save(plan);
    }

    public List<Plan> getPlansByTenant(Long tenantId) {
        return planRepository.findByTenantId(tenantId);
    }
}