package com.ridedispatch.engine;

import com.ridedispatch.config.DispatchConfig;
import com.ridedispatch.repository.DriverRepository;
import com.ridedispatch.repository.RideRepository;
import com.ridedispatch.service.GeohashIndexService;
import com.ridedispatch.model.Driver.DriverStatus;
import com.ridedispatch.model.Ride.RideStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Calculates surge pricing based on supply/demand ratio.
 * Supports both global surge and zone-level surge using geohash density.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SurgePricingEngine {

    private final DriverRepository driverRepository;
    private final RideRepository rideRepository;
    private final GeohashIndexService geohashIndexService;
    private final DispatchConfig config;

    /**
     * Global surge multiplier based on overall supply/demand.
     */
    public BigDecimal calculateSurgeMultiplier() {
        long onlineDrivers = driverRepository.countByStatus(DriverStatus.ONLINE);
        long pendingRides = rideRepository.countByStatusSince(
                RideStatus.REQUESTED, LocalDateTime.now().minusMinutes(5));

        if (onlineDrivers == 0) {
            return BigDecimal.valueOf(3.0);
        }

        double demandSupplyRatio = (double) pendingRides / onlineDrivers;
        double multiplier = computeMultiplier(demandSupplyRatio);

        log.debug("Global surge: {} online, {} pending, ratio={}, multiplier={}",
                onlineDrivers, pendingRides, demandSupplyRatio, multiplier);

        return BigDecimal.valueOf(multiplier).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Zone-level surge multiplier using geohash driver density.
     * Falls back to global surge if zone data is insufficient.
     */
    public BigDecimal calculateZoneSurge(double pickupLat, double pickupLng) {
        long driversInArea = geohashIndexService.getDriverCountInArea(pickupLat, pickupLng);

        if (driversInArea == 0) {
            return calculateSurgeMultiplier(); // fall back to global
        }

        long pendingRides = rideRepository.countByStatusSince(
                RideStatus.REQUESTED, LocalDateTime.now().minusMinutes(5));

        // Scale pending rides estimate to zone level (~1/10th of total for a single zone)
        double zoneDemand = Math.max(1, pendingRides * 0.1);
        double demandSupplyRatio = zoneDemand / driversInArea;
        double multiplier = computeMultiplier(demandSupplyRatio);

        log.debug("Zone surge at ({},{}): {} drivers in area, ratio={}, multiplier={}",
                pickupLat, pickupLng, driversInArea, demandSupplyRatio, multiplier);

        return BigDecimal.valueOf(multiplier).setScale(2, RoundingMode.HALF_UP);
    }

    private double computeMultiplier(double demandSupplyRatio) {
        if (demandSupplyRatio <= config.getSurgeThreshold()) {
            return 1.0;
        } else if (demandSupplyRatio <= 1.5) {
            return 1.0 + (demandSupplyRatio - config.getSurgeThreshold()) * 0.5;
        } else if (demandSupplyRatio <= 2.5) {
            return 1.5 + (demandSupplyRatio - 1.5) * 0.8;
        } else {
            return Math.min(3.0, 2.3 + (demandSupplyRatio - 2.5) * 0.3);
        }
    }
}
