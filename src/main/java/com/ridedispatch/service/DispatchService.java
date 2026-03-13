package com.ridedispatch.service;

import com.ridedispatch.config.DispatchConfig;
import com.ridedispatch.config.KafkaConfig;
import com.ridedispatch.engine.DispatchEngine;
import com.ridedispatch.event.RideRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Orchestrates the dispatch matching process.
 * Called by the background worker when a ride request event is consumed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchService {

    private final DispatchEngine dispatchEngine;
    private final RideService rideService;
    private final DispatchConfig config;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Process a ride request and attempt to match with a driver.
     * Implements retry with expanding radius.
     */
    public void processRideRequest(RideRequestedEvent event) {
        log.info("Processing dispatch for ride {}, attempt {}", event.getRideId(), event.getAttemptNumber());

        Optional<DispatchEngine.DriverMatch> match = dispatchEngine.findBestDriver(
                event.getPickupLat(), event.getPickupLng(), event.getAttemptNumber());

        if (match.isPresent()) {
            DispatchEngine.DriverMatch driverMatch = match.get();
            log.info("Found driver {} for ride {} (distance: {}km, ETA: {} min)",
                    driverMatch.getDriverId(), event.getRideId(),
                    driverMatch.getDistanceKm(), driverMatch.getEstimatedEtaMinutes());

            try {
                rideService.assignDriver(event.getRideId(), driverMatch.getDriverId(),
                        driverMatch.getEstimatedEtaMinutes());
            } catch (Exception e) {
                log.error("Failed to assign driver {} to ride {}: {}",
                        driverMatch.getDriverId(), event.getRideId(), e.getMessage());
                retryDispatch(event);
            }
        } else {
            retryDispatch(event);
        }
    }

    private void retryDispatch(RideRequestedEvent event) {
        if (event.getAttemptNumber() < config.getMaxRetryAttempts()) {
            log.info("No driver found for ride {}, scheduling retry {} of {}",
                    event.getRideId(), event.getAttemptNumber() + 1, config.getMaxRetryAttempts());

            RideRequestedEvent retryEvent = RideRequestedEvent.builder()
                    .rideId(event.getRideId())
                    .riderId(event.getRiderId())
                    .pickupLat(event.getPickupLat())
                    .pickupLng(event.getPickupLng())
                    .dropLat(event.getDropLat())
                    .dropLng(event.getDropLng())
                    .rideType(event.getRideType())
                    .attemptNumber(event.getAttemptNumber() + 1)
                    .build();

            // Re-publish with delay (Kafka doesn't natively support delays,
            // so in production you'd use a delay topic or scheduler)
            kafkaTemplate.send(KafkaConfig.RIDE_REQUESTS_TOPIC,
                    event.getRideId().toString(), retryEvent);
        } else {
            log.warn("Max retry attempts reached for ride {}. No driver available.", event.getRideId());
        }
    }
}
