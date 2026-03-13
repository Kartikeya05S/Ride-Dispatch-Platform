package com.ridedispatch.service;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages driver locations using Redis GEO commands (GEOADD, GEOSEARCH)
 * for O(log N) nearest-neighbor lookups backed by a sorted set with geohash scoring.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocationService {

    private static final String DRIVERS_GEO_KEY = "drivers:geo";
    private static final String DRIVER_META_KEY = "driver:meta:";
    private static final Duration META_TTL = Duration.ofMinutes(5);
    private static final int MAX_RESULTS = 50;

    private final StringRedisTemplate stringRedisTemplate;
    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * Update a driver's location using Redis GEOADD.
     * Stores metadata (timestamp) in a separate hash for staleness checks.
     */
    public void updateLocation(UUID driverId, double latitude, double longitude) {
        String member = driverId.toString();

        // GEOADD drivers:geo longitude latitude driverId
        stringRedisTemplate.opsForGeo().add(DRIVERS_GEO_KEY,
                new Point(longitude, latitude), member);

        // Store metadata for this driver (timestamp for TTL-like staleness detection)
        String metaKey = DRIVER_META_KEY + member;
        redisTemplate.opsForHash().put(metaKey, "timestamp",
                String.valueOf(System.currentTimeMillis()));
        redisTemplate.expire(metaKey, META_TTL);

        log.debug("GEOADD driver {} at ({}, {})", driverId, latitude, longitude);
    }

    /**
     * Remove a driver from the GEO index (when going offline or assigned).
     */
    public void removeLocation(UUID driverId) {
        String member = driverId.toString();
        stringRedisTemplate.opsForGeo().remove(DRIVERS_GEO_KEY, member);
        redisTemplate.delete(DRIVER_META_KEY + member);
        log.debug("Removed driver {} from geo index", driverId);
    }

    /**
     * Find nearby drivers using Redis GEOSEARCH.
     * Returns results pre-sorted by distance ascending — no in-memory re-sort needed.
     */
    public List<DriverLocation> findNearbyDrivers(double lat, double lng, double radiusKm) {
        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                stringRedisTemplate.opsForGeo().search(
                        DRIVERS_GEO_KEY,
                        GeoReference.fromCoordinate(lng, lat),
                        new Distance(radiusKm, Metrics.KILOMETERS),
                        RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                                .includeCoordinates()
                                .includeDistance()
                                .sortAscending()
                                .limit(MAX_RESULTS));

        if (results == null) {
            return Collections.emptyList();
        }

        return results.getContent().stream()
                .map(result -> {
                    RedisGeoCommands.GeoLocation<String> location = result.getContent();
                    Point point = location.getPoint();
                    double distanceKm = result.getDistance().in(Metrics.KILOMETERS).getValue();
                    return new DriverLocation(
                            UUID.fromString(location.getName()),
                            point.getY(),  // latitude
                            point.getX(),  // longitude
                            System.currentTimeMillis(),
                            distanceKm
                    );
                })
                .collect(Collectors.toList());
    }

    /**
     * Get a specific driver's cached location from the GEO index.
     */
    public Optional<DriverLocation> getDriverLocation(UUID driverId) {
        String member = driverId.toString();
        List<Point> positions = stringRedisTemplate.opsForGeo()
                .position(DRIVERS_GEO_KEY, member);

        if (positions == null || positions.isEmpty() || positions.get(0) == null) {
            return Optional.empty();
        }

        Point point = positions.get(0);
        return Optional.of(new DriverLocation(
                driverId,
                point.getY(),  // latitude
                point.getX(),  // longitude
                System.currentTimeMillis(),
                0.0
        ));
    }

    /**
     * Get count of drivers currently in the GEO index.
     */
    public long getIndexedDriverCount() {
        Long size = stringRedisTemplate.opsForZSet().size(DRIVERS_GEO_KEY);
        return size != null ? size : 0;
    }

    @Data
    @AllArgsConstructor
    public static class DriverLocation {
        private UUID driverId;
        private double latitude;
        private double longitude;
        private long timestamp;
        private double distanceKm;
    }
}
