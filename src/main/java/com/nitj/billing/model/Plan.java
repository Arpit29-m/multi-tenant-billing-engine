package com.nitj.billing.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name="plans")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Plan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String planName;
    @Column(nullable = false,precision = 12,scale = 4)
    private BigDecimal price;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private com.nitj.billing.enums.BillingCycle billingCycle;
    @Column(nullable = false)
    private String currency;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    private LocalDateTime createdAt;


    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getPlanName() { return planName; }
    public void setPlanName(String planName) { this.planName = planName; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public com.nitj.billing.enums.BillingCycle getBillingCycle() { return billingCycle; }
    public void setBillingCycle(com.nitj.billing.enums.BillingCycle billingCycle) { this.billingCycle = billingCycle; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    private static final java.util.Map<String, BigDecimal> DEFAULT_RATES =
            java.util.Map.of("API_CALLS", new BigDecimal("0.10"));

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "plan_metric_rates", joinColumns = @JoinColumn(name = "plan_id"))
    @MapKeyColumn(name = "metric_name")
    @Column(name = "rate", nullable = false, precision = 12, scale = 4)
    private java.util.Map<String, BigDecimal> metricRates = new java.util.HashMap<>();

    public java.util.Map<String, BigDecimal> getMetricRates() { return metricRates; }

    public java.util.Map<String, BigDecimal> effectiveRates() {
        java.util.Map<String, BigDecimal> rates = new java.util.TreeMap<>(DEFAULT_RATES);
        rates.putAll(metricRates);
        return rates;
    }
}


