package com.nitj.billing.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {
    public static final String OVERDUE_INVOICES = "invoice-overdue-notifications";
    @Bean
    public NewTopic overdueInvoicesTopic(){
        return TopicBuilder.name(OVERDUE_INVOICES)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
