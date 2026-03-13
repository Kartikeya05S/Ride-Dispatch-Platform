package com.ridedispatch.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Configuration
public class KafkaConfig {

    public static final String RIDE_REQUESTS_TOPIC = "ride-requests";
    public static final String RIDE_ASSIGNMENTS_TOPIC = "ride-assignments";
    public static final String DRIVER_LOCATIONS_TOPIC = "driver-locations";

    @Value("${spring.kafka.bootstrap-servers:localhost:9092}")
    private String bootstrapServers;

    @Value("${dispatch.kafka.dispatch-concurrency:6}")
    private int dispatchConcurrency;

    @Value("${dispatch.kafka.location-concurrency:6}")
    private int locationConcurrency;

    // --- Topics ---

    @Bean
    public NewTopic rideRequestsTopic() {
        return TopicBuilder.name(RIDE_REQUESTS_TOPIC)
                .partitions(6)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic rideAssignmentsTopic() {
        return TopicBuilder.name(RIDE_ASSIGNMENTS_TOPIC)
                .partitions(6)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic driverLocationsTopic() {
        return TopicBuilder.name(DRIVER_LOCATIONS_TOPIC)
                .partitions(6)
                .replicas(1)
                .build();
    }

    // --- Consumer Factory ---

    private Map<String, Object> consumerProps(String groupId) {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class);
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "com.ridedispatch.event");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 10);
        return props;
    }

    // --- Dispatch Worker Pool (6 concurrent consumers matching partition count) ---

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, Object> dispatchListenerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, Object> factory =
                new ConcurrentKafkaListenerContainerFactory<>();

        factory.setConsumerFactory(new DefaultKafkaConsumerFactory<>(
                consumerProps("dispatch-worker-group")));
        factory.setConcurrency(dispatchConcurrency);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);

        // Retry 3 times with 1s backoff, then log and skip
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                (record, exception) -> log.error(
                        "Dispatch failed after retries for key={}: {}",
                        record.key(), exception.getMessage()),
                new FixedBackOff(1000L, 3));
        factory.setCommonErrorHandler(errorHandler);

        return factory;
    }

    // --- Location Worker Pool (batch mode for high-throughput location updates) ---

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, Object> locationListenerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, Object> factory =
                new ConcurrentKafkaListenerContainerFactory<>();

        factory.setConsumerFactory(new DefaultKafkaConsumerFactory<>(
                consumerProps("location-worker-group")));
        factory.setConcurrency(locationConcurrency);
        factory.setBatchListener(true);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.BATCH);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                (record, exception) -> log.warn(
                        "Location update failed for key={}: {}",
                        record.key(), exception.getMessage()),
                new FixedBackOff(500L, 2));
        factory.setCommonErrorHandler(errorHandler);

        return factory;
    }
}
