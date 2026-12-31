package com.example.Gatekeeper.analyatic_service.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    // Spring Kafka's default gives up after a few attempts, which would lose events while MongoDB is down.
    @Bean
    public CommonErrorHandler kafkaErrorHandler(
            @Value("${analytics.kafka.retry-interval-ms}") long retryIntervalMs) {
        return new DefaultErrorHandler(new FixedBackOff(retryIntervalMs, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
