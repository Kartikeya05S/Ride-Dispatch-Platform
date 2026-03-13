package com.ridedispatch.worker;

import com.ridedispatch.config.KafkaConfig;
import com.ridedispatch.event.RideRequestedEvent;
import com.ridedispatch.service.DispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Background worker that consumes ride request events from Kafka
 * and triggers the dispatch matching process asynchronously.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchWorker {

    private final DispatchService dispatchService;

    @KafkaListener(
            topics = KafkaConfig.RIDE_REQUESTS_TOPIC,
            containerFactory = "dispatchListenerFactory",
            properties = {
                "spring.json.value.default.type=com.ridedispatch.event.RideRequestedEvent"
            }
    )
    public void handleRideRequest(RideRequestedEvent event) {
        log.info("[Worker-{}] Dispatch received ride {}, attempt {}",
                Thread.currentThread().getName(), event.getRideId(), event.getAttemptNumber());
        dispatchService.processRideRequest(event);
    }
}
