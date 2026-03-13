package com.ridedispatch.engine;

import com.ridedispatch.config.DispatchConfig;
import com.ridedispatch.service.LocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Core dispatch matching engine.
 * Finds the nearest available driver using Redis GEO-backed
 * spatial queries with pre-sorted distance results.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchEngine {

    private final LocationService locationService;
    private final DispatchConfig config;

    /**
     * Matches a ride request to the nearest available driver.
     * Expands search radius progressively if no drivers found nearby.
     * Results come pre-sorted by distance from Redis GEOSEARCH.
     *
     * @return Optional containing the matched driver, empty if none found
     */
    public Optional<DriverMatch> findBestDriver(double pickupLat, double pickupLng, int attempt) {
        double searchRadius = config.getSearchRadiusKm() * (1 + (attempt * 0.5));
        searchRadius = Math.min(searchRadius, config.getMaxSearchRadiusKm());

        log.info("Searching for drivers within {}km of ({}, {}), attempt {}",
                searchRadius, pickupLat, pickupLng, attempt);

        List<LocationService.DriverLocation> nearbyDrivers =
                locationService.findNearbyDrivers(pickupLat, pickupLng, searchRadius);

        if (nearbyDrivers.isEmpty()) {
            log.info("No drivers found within {}km radius", searchRadius);
            return Optional.empty();
        }

        // Results are already sorted by distance from Redis GEOSEARCH — take the first
        LocationService.DriverLocation nearest = nearbyDrivers.get(0);
        int eta = GeoUtils.estimateEtaMinutes(nearest.getDistanceKm());

        log.info("Best match: driver {} at {}km, ETA {} min",
                nearest.getDriverId(), String.format("%.2f", nearest.getDistanceKm()), eta);

        return Optional.of(new DriverMatch(
                nearest.getDriverId(),
                nearest.getDistanceKm(),
                eta,
                nearest.getLatitude(),
                nearest.getLongitude()
        ));
    }

    /**
     * Calculate estimated fare based on distance and surge.
     */
    public double estimateFare(double pickupLat, double pickupLng,
                                double dropLat, double dropLng, double surgeMultiplier) {
        double distanceKm = GeoUtils.haversineDistance(pickupLat, pickupLng, dropLat, dropLng);
        double baseFare = 2.50;
        double perKmRate = 1.50;
        double perMinRate = 0.25;
        int estimatedMinutes = GeoUtils.estimateEtaMinutes(distanceKm);

        double fare = baseFare + (distanceKm * perKmRate) + (estimatedMinutes * perMinRate);
        return Math.round(fare * surgeMultiplier * 100.0) / 100.0;
    }

    @lombok.Data
    @lombok.AllArgsConstructor
    public static class DriverMatch {
        private UUID driverId;
        private double distanceKm;
        private int estimatedEtaMinutes;
        private double driverLat;
        private double driverLng;
    }
}
