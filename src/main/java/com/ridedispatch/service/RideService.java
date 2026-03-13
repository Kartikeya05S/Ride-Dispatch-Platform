package com.ridedispatch.service;

import com.ridedispatch.config.KafkaConfig;
import com.ridedispatch.dto.*;
import com.ridedispatch.engine.GeoUtils;
import com.ridedispatch.engine.SurgePricingEngine;
import com.ridedispatch.event.RideRequestedEvent;
import com.ridedispatch.exception.InvalidRideStateException;
import com.ridedispatch.exception.ResourceNotFoundException;
import com.ridedispatch.model.Driver;
import com.ridedispatch.model.Ride;
import com.ridedispatch.model.Ride.RideStatus;
import com.ridedispatch.repository.RideRepository;
import com.ridedispatch.repository.RiderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RideService {

    private final RideRepository rideRepository;
    private final RiderRepository riderRepository;
    private final DriverService driverService;
    private final SurgePricingEngine surgePricingEngine;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Transactional
    public RideResponse requestRide(RideRequestDto request) {
        riderRepository.findById(request.getRiderId())
                .orElseThrow(() -> new ResourceNotFoundException("Rider", request.getRiderId()));

        BigDecimal surgeMultiplier = surgePricingEngine.calculateSurgeMultiplier();
        double distanceKm = GeoUtils.haversineDistance(
                request.getPickupLat(), request.getPickupLng(),
                request.getDropLat(), request.getDropLng());
        double baseFare = 2.50 + (distanceKm * 1.50) +
                (GeoUtils.estimateEtaMinutes(distanceKm) * 0.25);
        BigDecimal estimatedFare = BigDecimal.valueOf(baseFare)
                .multiply(surgeMultiplier)
                .setScale(2, java.math.RoundingMode.HALF_UP);

        Ride ride = Ride.builder()
                .riderId(request.getRiderId())
                .pickupLat(request.getPickupLat())
                .pickupLng(request.getPickupLng())
                .dropLat(request.getDropLat())
                .dropLng(request.getDropLng())
                .rideType(Ride.RideType.valueOf(request.getRideType().toUpperCase()))
                .status(RideStatus.REQUESTED)
                .estimatedFare(estimatedFare)
                .surgeMultiplier(surgeMultiplier)
                .distanceKm(distanceKm)
                .build();

        ride = rideRepository.save(ride);
        log.info("Ride requested: {} by rider {} (surge: {}x, fare: ${})",
                ride.getId(), request.getRiderId(), surgeMultiplier, estimatedFare);

        // Publish event to Kafka AFTER transaction commits to prevent message-before-commit
        final UUID rideId = ride.getId();
        RideRequestedEvent event = RideRequestedEvent.builder()
                .rideId(rideId)
                .riderId(request.getRiderId())
                .pickupLat(request.getPickupLat())
                .pickupLng(request.getPickupLng())
                .dropLat(request.getDropLat())
                .dropLng(request.getDropLng())
                .rideType(request.getRideType())
                .attemptNumber(1)
                .build();

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                kafkaTemplate.send(KafkaConfig.RIDE_REQUESTS_TOPIC, rideId.toString(), event);
                log.debug("Kafka dispatch event published after commit for ride {}", rideId);
            }
        });

        return RideResponse.from(ride);
    }

    public RideResponse getRide(UUID rideId) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride", rideId));

        RideResponse response = RideResponse.from(ride);

        if (ride.getDriverId() != null) {
            Driver driver = driverService.getDriver(ride.getDriverId());
            response.setDriver(RideResponse.DriverInfo.builder()
                    .id(driver.getId())
                    .name(driver.getName())
                    .phone(driver.getPhone())
                    .licensePlate(driver.getLicensePlate())
                    .rating(driver.getRating())
                    .latitude(driver.getLatitude())
                    .longitude(driver.getLongitude())
                    .build());
        }

        return response;
    }

    @Transactional
    public RideResponse assignDriver(UUID rideId, UUID driverId, int etaMinutes) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride", rideId));

        if (ride.getStatus() != RideStatus.REQUESTED) {
            throw new InvalidRideStateException("Ride is not in REQUESTED state: " + ride.getStatus());
        }

        ride.setDriverId(driverId);
        ride.setStatus(RideStatus.DRIVER_ASSIGNED);
        ride.setEstimatedEtaMinutes(etaMinutes);
        ride = rideRepository.save(ride);

        driverService.markBusy(driverId);

        log.info("Ride {} assigned to driver {}, ETA: {} min", rideId, driverId, etaMinutes);

        RideResponse response = RideResponse.from(ride);
        Driver driver = driverService.getDriver(driverId);
        response.setDriver(RideResponse.DriverInfo.builder()
                .id(driver.getId())
                .name(driver.getName())
                .phone(driver.getPhone())
                .licensePlate(driver.getLicensePlate())
                .rating(driver.getRating())
                .latitude(driver.getLatitude())
                .longitude(driver.getLongitude())
                .build());

        return response;
    }

    @Transactional
    public RideResponse startRide(UUID rideId) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride", rideId));

        if (ride.getStatus() != RideStatus.DRIVER_ASSIGNED &&
            ride.getStatus() != RideStatus.DRIVER_ARRIVING) {
            throw new InvalidRideStateException(
                    "Ride must be DRIVER_ASSIGNED or DRIVER_ARRIVING to start, current: " + ride.getStatus());
        }

        ride.setStatus(RideStatus.RIDE_STARTED);
        ride.setStartedAt(LocalDateTime.now());
        ride = rideRepository.save(ride);

        log.info("Ride {} started", rideId);
        return RideResponse.from(ride);
    }

    @Transactional
    public RideResponse completeRide(UUID rideId) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride", rideId));

        if (ride.getStatus() != RideStatus.RIDE_STARTED) {
            throw new InvalidRideStateException("Ride must be RIDE_STARTED to complete, current: " + ride.getStatus());
        }

        ride.setStatus(RideStatus.RIDE_COMPLETED);
        ride.setCompletedAt(LocalDateTime.now());
        ride.setActualFare(ride.getEstimatedFare());
        ride = rideRepository.save(ride);

        if (ride.getDriverId() != null) {
            driverService.markOnline(ride.getDriverId());
        }

        log.info("Ride {} completed", rideId);
        return RideResponse.from(ride);
    }

    @Transactional
    public RideResponse cancelRide(RideCancellationRequest request) {
        Ride ride = rideRepository.findById(request.getRideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride", request.getRideId()));

        if (ride.getStatus() == RideStatus.RIDE_COMPLETED ||
            ride.getStatus() == RideStatus.CANCELLED) {
            throw new InvalidRideStateException("Cannot cancel ride in state: " + ride.getStatus());
        }

        UUID previousDriver = ride.getDriverId();
        ride.setStatus(RideStatus.CANCELLED);
        ride.setCancelledBy(request.getCancelledBy());
        ride.setCancellationReason(request.getReason());
        ride = rideRepository.save(ride);

        if (previousDriver != null) {
            driverService.markOnline(previousDriver);

            // If driver cancelled, re-dispatch after transaction commits
            if ("DRIVER".equalsIgnoreCase(request.getCancelledBy())) {
                log.info("Driver cancelled ride {}, scheduling re-dispatch", ride.getId());
                final Ride cancelledRide = ride;
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        reDispatch(cancelledRide);
                    }
                });
            }
        }

        log.info("Ride {} cancelled by {}", ride.getId(), request.getCancelledBy());
        return RideResponse.from(ride);
    }

    @Transactional
    void reDispatch(Ride cancelledRide) {
        Ride newRide = Ride.builder()
                .riderId(cancelledRide.getRiderId())
                .pickupLat(cancelledRide.getPickupLat())
                .pickupLng(cancelledRide.getPickupLng())
                .dropLat(cancelledRide.getDropLat())
                .dropLng(cancelledRide.getDropLng())
                .rideType(cancelledRide.getRideType())
                .estimatedFare(cancelledRide.getEstimatedFare())
                .surgeMultiplier(cancelledRide.getSurgeMultiplier())
                .distanceKm(cancelledRide.getDistanceKm())
                .status(RideStatus.REQUESTED)
                .build();

        newRide = rideRepository.save(newRide);

        RideRequestedEvent event = RideRequestedEvent.builder()
                .rideId(newRide.getId())
                .riderId(newRide.getRiderId())
                .pickupLat(newRide.getPickupLat())
                .pickupLng(newRide.getPickupLng())
                .dropLat(newRide.getDropLat())
                .dropLng(newRide.getDropLng())
                .rideType(newRide.getRideType().name())
                .attemptNumber(1)
                .build();

        kafkaTemplate.send(KafkaConfig.RIDE_REQUESTS_TOPIC, newRide.getId().toString(), event);
    }

    @Transactional
    public void rateDriver(RatingRequest request) {
        Ride ride = rideRepository.findById(request.getRideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride", request.getRideId()));

        if (ride.getStatus() != RideStatus.RIDE_COMPLETED) {
            throw new InvalidRideStateException("Can only rate completed rides");
        }

        ride.setDriverRating(request.getRating());
        rideRepository.save(ride);

        if (ride.getDriverId() != null) {
            Driver driver = driverService.getDriver(ride.getDriverId());
            double newRating = ((driver.getRating() * driver.getTotalRides()) + request.getRating())
                    / (driver.getTotalRides() + 1);
            driver.setRating(Math.round(newRating * 100.0) / 100.0);
            driver.setTotalRides(driver.getTotalRides() + 1);
        }

        log.info("Ride {} driver rated: {}", request.getRideId(), request.getRating());
    }
}
