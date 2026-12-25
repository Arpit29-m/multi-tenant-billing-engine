package com.nitj.billing.service;

import com.nitj.billing.config.KafkaTopicConfig;
import com.nitj.billing.enums.AgingBucket;
import com.nitj.billing.enums.InvoiceStatus;
import com.nitj.billing.event.InvoiceOverdueEvent;
import com.nitj.billing.model.Invoice;
import com.nitj.billing.repository.InvoiceRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class OverdueService {
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private KafkaTemplate<String, InvoiceOverdueEvent> kafkaTemplate;
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean publishIfDue(Long invoiceId, LocalDateTime now) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId).orElse(null);
        if (invoice == null || invoice.getDueDate() == null
                || (invoice.getStatus() != InvoiceStatus.PENDING && invoice.getStatus() != InvoiceStatus.OVERDUE)) {
            return false;
        }
        long days = ChronoUnit.DAYS.between(invoice.getDueDate(), now);
        AgingBucket bucket = bucketFor(days);
        if (bucket == AgingBucket.CURRENT || bucket == invoice.getOverdueBucket()) {
            return false;
        }
        send(new InvoiceOverdueEvent(invoice.getId(), invoice.getTenant().getId(),
                invoice.getCustomer().getEmail(), invoice.getTotalAmount(), days, bucket));
        invoice.setStatus(InvoiceStatus.OVERDUE);
        invoice.setOverdueBucket(bucket);
        return true;
    }
    private static AgingBucket bucketFor(long days) {
        if (days < 1) return AgingBucket.CURRENT;
        if (days <= 30) return AgingBucket.BUCKET_30;
        if (days <= 60) return AgingBucket.BUCKET_60;
        return AgingBucket.BUCKET_90_PLUS;
    }
    private void send(InvoiceOverdueEvent event) {
        try {
            kafkaTemplate.send(KafkaTopicConfig.OVERDUE_INVOICES, String.valueOf(event.tenantId()), event)
                    .get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Could not publish overdue event", e);
        }
    }
}