package com.nitj.billing.service;

import com.nitj.billing.enums.SubscriptionStatus;
import com.nitj.billing.exception.NotFoundException;
import com.nitj.billing.model.Subscription;
import com.nitj.billing.model.UsageEvent;
import com.nitj.billing.repository.SubscriptionRepository;
import com.nitj.billing.repository.UsageEventRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class UsageService {
    @Autowired
    private UsageEventRepository usageEventRepository;
    @Autowired
    private SubscriptionRepository subscriptionRepository;
    @Transactional
    public UsageEvent recordUsage(Long tenantId, Long customerId, String metricName, BigDecimal quantity){
        Subscription activeSubscription = subscriptionRepository
                .findByTenantIdAndCustomerIdAndStatus(tenantId, customerId, SubscriptionStatus.ACTIVE)
                .orElseThrow(() -> new NotFoundException(
                        "No active subscription contract found for this customer. Cannot ingest usage."));
        if (!activeSubscription.getPlan().effectiveRates().containsKey(metricName)) {
            throw new com.nitj.billing.exception.BadRequestException("The plan has no rate for this metric.");
        }
        UsageEvent event = new UsageEvent();
        event.setSubscription(activeSubscription);
        event.setMetricName(metricName);
        event.setQuantity(quantity);

        return usageEventRepository.save(event);
    }
    public BigDecimal getUsageSum(Long subscriptionId, String metricName, LocalDateTime start, LocalDateTime end){
        return usageEventRepository.getAccumulatedUsage(subscriptionId, metricName, start, end);
    }
}
