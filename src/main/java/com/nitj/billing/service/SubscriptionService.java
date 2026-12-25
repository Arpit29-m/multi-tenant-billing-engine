package com.nitj.billing.service;

import com.nitj.billing.enums.SubscriptionStatus;
import com.nitj.billing.exception.ConflictException;
import com.nitj.billing.exception.NotFoundException;
import com.nitj.billing.model.Customer;
import com.nitj.billing.model.Plan;
import com.nitj.billing.model.Subscription;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.CustomerRepository;
import com.nitj.billing.repository.PlanRepository;
import com.nitj.billing.repository.SubscriptionRepository;
import com.nitj.billing.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SubscriptionService {
    @Autowired
    private SubscriptionRepository subscriptionRepository;
    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private CustomerRepository customerRepository;
    @Autowired
    private PlanRepository planRepository;
    public Subscription createSubscription(Long tenantId,Long customerId,Long planId){
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new NotFoundException("Tenant with ID " + tenantId + " not found."));
        Customer customer = customerRepository.findByIdAndTenantId(customerId, tenantId)
                .orElseThrow(() -> new NotFoundException("Customer with ID " + customerId + " not found."));
        Plan plan = planRepository.findByIdAndTenantId(planId, tenantId)
                .orElseThrow(() -> new NotFoundException("Plan with ID " + planId + " not found."));
        subscriptionRepository.findByCustomerIdAndStatus(customerId, SubscriptionStatus.ACTIVE)
                .ifPresent(s -> {
                    throw new ConflictException("Customer already has an ACTIVE subscription (ID: " + s.getId() + "). Cancel or upgrade it first.");
                });
        Subscription subscription = new Subscription();
        subscription.setTenant(tenant);
        subscription.setCustomer(customer);
        subscription.setPlan(plan);
        subscription.setStatus(SubscriptionStatus.ACTIVE);

        LocalDateTime now = LocalDateTime.now();
        subscription.setStartDate(now);
        subscription.setNextBillingDate(plan.getBillingCycle().advance(now));
        try {
            return subscriptionRepository.saveAndFlush(subscription);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Customer already has an ACTIVE subscription.");
        }
    }
    public List<Subscription> getSubscriptionsByTenant(Long tenantId) {
        return subscriptionRepository.findByTenantId(tenantId);
    }
}
