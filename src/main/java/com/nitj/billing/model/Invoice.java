package com.nitj.billing.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nitj.billing.enums.InvoiceStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name="invoices")
public class Invoice{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Customer customer;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Tenant tenant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceStatus status;

    @Column(nullable = false,precision = 12,scale = 4)
    private BigDecimal totalAmount;
    // API field "issueDate" is stored as "created_at"; renaming the column needs a data migration
    @Column(name="created_at",nullable = false)
    private LocalDateTime issueDate;

    @Column(name="due_date",nullable = false)
    private LocalDateTime dueDate;

    @Column(name = "subscription_id")
    private Long subscriptionId;
    @Column(name = "period_start")
    private LocalDateTime periodStart;
    @Column(name = "period_end")
    private LocalDateTime periodEnd;

    public void setBillingPeriod(Long subscriptionId, LocalDateTime start, LocalDateTime end) {
        this.subscriptionId = subscriptionId;
        this.periodStart = start;
        this.periodEnd = end;
    }

    @Version
    @Column(name="version")
    private Long version;
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InvoiceLineItem> lineItems = new ArrayList<>();


    @PrePersist
    protected void onCreate() {
        if (this.issueDate == null) {
            this.issueDate = LocalDateTime.now();
        }
        if(this.dueDate==null){
            this.dueDate=LocalDateTime.now().plusDays(14);
        }
    }
    public void addLineItem(InvoiceLineItem item) {
        lineItems.add(item);
        item.setInvoice(this);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public Tenant getTenant() {
        return tenant;
    }

    public void setTenant(Tenant tenant) {
        this.tenant = tenant;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public void setStatus(InvoiceStatus status) {
        this.status = status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }

    public List<InvoiceLineItem> getLineItems() {
        return lineItems;
    }

    public void setLineItems(List<InvoiceLineItem> lineItems) {
        this.lineItems = lineItems;
    }
    public LocalDateTime getIssueDate() {
        return issueDate;
    }

    public void setIssueDate(LocalDateTime issueDate) {
        this.issueDate = issueDate;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
    @Enumerated(EnumType.STRING)
    @Column(name = "overdue_bucket")
    private com.nitj.billing.enums.AgingBucket overdueBucket;

    @com.fasterxml.jackson.annotation.JsonIgnore
    public com.nitj.billing.enums.AgingBucket getOverdueBucket() { return overdueBucket; }
    public void setOverdueBucket(com.nitj.billing.enums.AgingBucket bucket) { this.overdueBucket = bucket; }
}
