package com.nitj.billing.event;

import com.nitj.billing.enums.AgingBucket;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceEventRoundTripTest {

    record Intruder(String value) {}

    @Test
    void eventSurvivesARoundTrip() throws Exception {
        InvoiceOverdueEvent event = new InvoiceOverdueEvent(
                7L, 3L, "a@b.example", new BigDecimal("100.2500"), 45L, AgingBucket.BUCKET_60);
        try (JsonSerializer<Object> serializer = new JsonSerializer<>();
             JsonDeserializer<Object> deserializer = configuredDeserializer()) {
            RecordHeaders headers = new RecordHeaders();
            byte[] sent = serializer.serialize("t", headers, event);
            Object received = deserializer.deserialize("t", headers, sent);
            assertInstanceOf(InvoiceOverdueEvent.class, received);
            assertArrayEquals(sent, serializer.serialize("t", new RecordHeaders(), received));
        }
    }

    @Test
    void aTypeOutsideTheEventPackageIsRejected() throws Exception {
        try (JsonSerializer<Object> serializer = new JsonSerializer<>();
             JsonDeserializer<Object> deserializer = configuredDeserializer()) {
            RecordHeaders headers = new RecordHeaders();
            byte[] sent = serializer.serialize("t", headers, new com.nitj.billing.enums.Intruder("x"));
            assertThrows(IllegalArgumentException.class, () -> deserializer.deserialize("t", headers, sent));
        }
    }

    private static JsonDeserializer<Object> configuredDeserializer() throws Exception {
        String trusted = PropertiesLoaderUtils.loadAllProperties("application.properties")
                .getProperty("spring.kafka.consumer.properties.spring.json.trusted.packages");
        JsonDeserializer<Object> deserializer = new JsonDeserializer<>();
        deserializer.configure(Map.of(JsonDeserializer.TRUSTED_PACKAGES, trusted), false);
        return deserializer;
    }
}