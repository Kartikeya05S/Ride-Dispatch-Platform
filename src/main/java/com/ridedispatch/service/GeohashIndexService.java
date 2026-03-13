package com.ridedispatch.service;

import com.ridedispatch.engine.GeoUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

/**
 * Maintains a secondary geohash-prefix index in Redis for zone-level operations:
 * surge pricing per zone, driver density heatmaps, and regional analytics.
 *
 * Each driver is placed into a Redis SET keyed by "geohash:{prefix}" at precision 6 (~1.2km cells).
 * The previous geohash is tracked so drivers are moved between cells on location updates.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GeohashIndexService {

    private static final int GEOHASH_PRECISION = 6; // ~1.2km cells
    private static final String GEOHASH_PREFIX = "geohash:";
    private static final String DRIVER_GEOHASH_KEY = "driver:geohash:";
    private static final Duration ZONE_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * Update a driver's geohash zone. Removes from old zone if the cell changed.
     */
    public void updateDriverZone(UUID driverId, double latitude, double longitude) {
        String member = driverId.toString();
        String newGeohash = GeoUtils.encodeGeohash(latitude, longitude, GEOHASH_PRECISION);
        String trackingKey = DRIVER_GEOHASH_KEY + member;

        // Check if driver was in a different cell before
        String previousGeohash = stringRedisTemplate.opsForValue().get(trackingKey);
        if (previousGeohash != null && !previousGeohash.equals(newGeohash)) {
            stringRedisTemplate.opsForSet().remove(GEOHASH_PREFIX + previousGeohash, member);
        }

        // Add to new cell
        stringRedisTemplate.opsForSet().add(GEOHASH_PREFIX + newGeohash, member);
        stringRedisTemplate.expire(GEOHASH_PREFIX + newGeohash, ZONE_TTL);

        // Track current geohash for this driver
        stringRedisTemplate.opsForValue().set(trackingKey, newGeohash, ZONE_TTL);

        log.debug("Driver {} in geohash zone {}", driverId, newGeohash);
    }

    /**
     * Remove a driver from their geohash zone (going offline).
     */
    public void removeDriverFromZone(UUID driverId) {
        String member = driverId.toString();
        String trackingKey = DRIVER_GEOHASH_KEY + member;
        String geohash = stringRedisTemplate.opsForValue().get(trackingKey);

        if (geohash != null) {
            stringRedisTemplate.opsForSet().remove(GEOHASH_PREFIX + geohash, member);
        }
        stringRedisTemplate.delete(trackingKey);
    }

    /**
     * Get the number of drivers in a specific geohash zone.
     */
    public long getDriverCountInZone(String geohash) {
        Long count = stringRedisTemplate.opsForSet().size(GEOHASH_PREFIX + geohash);
        return count != null ? count : 0;
    }

    /**
     * Get the number of drivers in a zone and all its neighbors (3x3 grid).
     * Useful for surge pricing — gives the supply in a ~3.6km area.
     */
    public long getDriverCountInArea(double lat, double lng) {
        String[] neighbors = GeoUtils.getNeighborGeohashes(lat, lng, GEOHASH_PRECISION);
        long total = 0;
        for (String geohash : neighbors) {
            total += getDriverCountInZone(geohash);
        }
        return total;
    }

    /**
     * Get the geohash for a given coordinate at the index precision.
     */
    public String getGeohash(double lat, double lng) {
        return GeoUtils.encodeGeohash(lat, lng, GEOHASH_PRECISION);
    }

    /**
     * Get all driver IDs in a specific geohash zone.
     */
    public Set<String> getDriversInZone(String geohash) {
        Set<String> members = stringRedisTemplate.opsForSet().members(GEOHASH_PREFIX + geohash);
        return members != null ? members : Collections.emptySet();
    }
}
