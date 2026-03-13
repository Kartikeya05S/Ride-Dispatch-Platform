package com.ridedispatch.engine;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeoUtilsTest {

    @Test
    void haversineDistance_samePoint_returnsZero() {
        double distance = GeoUtils.haversineDistance(37.7749, -122.4194, 37.7749, -122.4194);
        assertEquals(0.0, distance, 0.001);
    }

    @Test
    void haversineDistance_knownPoints_returnsCorrectDistance() {
        // SF to Oakland is roughly 13km
        double distance = GeoUtils.haversineDistance(37.7749, -122.4194, 37.8044, -122.2712);
        assertTrue(distance > 12 && distance < 15, "Distance should be ~13km, was: " + distance);
    }

    @Test
    void haversineDistance_shortDistance_isAccurate() {
        // ~1.1km apart in SF
        double distance = GeoUtils.haversineDistance(37.7749, -122.4194, 37.7849, -122.4194);
        assertTrue(distance > 1.0 && distance < 1.2, "Distance should be ~1.1km, was: " + distance);
    }

    @Test
    void estimateEtaMinutes_shortDistance_returnsMinimumOne() {
        int eta = GeoUtils.estimateEtaMinutes(0.1);
        assertTrue(eta >= 1);
    }

    @Test
    void estimateEtaMinutes_fiveKm_returnsReasonableEta() {
        int eta = GeoUtils.estimateEtaMinutes(5.0);
        // 5km * 1.4 road factor = 7km at 30km/h = ~14 min
        assertTrue(eta >= 10 && eta <= 20, "ETA should be ~14 min, was: " + eta);
    }

    // --- Geohash tests ---

    @Test
    void encodeGeohash_returnsConsistentResult() {
        String hash1 = GeoUtils.encodeGeohash(37.7749, -122.4194, 6);
        String hash2 = GeoUtils.encodeGeohash(37.7749, -122.4194, 6);
        assertEquals(hash1, hash2);
    }

    @Test
    void encodeGeohash_returnsCorrectLength() {
        for (int precision = 1; precision <= 8; precision++) {
            String hash = GeoUtils.encodeGeohash(37.7749, -122.4194, precision);
            assertEquals(precision, hash.length(),
                    "Geohash at precision " + precision + " should be " + precision + " chars");
        }
    }

    @Test
    void encodeGeohash_nearbyPointsSharePrefix() {
        // Two points ~100m apart should share a 5-char prefix (~4.9km cell)
        String hash1 = GeoUtils.encodeGeohash(37.7749, -122.4194, 5);
        String hash2 = GeoUtils.encodeGeohash(37.7751, -122.4191, 5);
        assertEquals(hash1, hash2, "Nearby points should share geohash prefix at precision 5");
    }

    @Test
    void encodeGeohash_distantPointsDiffer() {
        // SF vs New York should differ even at precision 1
        String sf = GeoUtils.encodeGeohash(37.7749, -122.4194, 3);
        String ny = GeoUtils.encodeGeohash(40.7128, -74.0060, 3);
        assertNotEquals(sf, ny);
    }

    @Test
    void encodeGeohash_knownValue() {
        // San Francisco should start with "9q8y" at precision 4
        String hash = GeoUtils.encodeGeohash(37.7749, -122.4194, 4);
        assertTrue(hash.startsWith("9q8y"),
                "SF geohash should start with 9q8y, got: " + hash);
    }

    @Test
    void getNeighborGeohashes_returnsNineHashes() {
        String[] neighbors = GeoUtils.getNeighborGeohashes(37.7749, -122.4194, 6);
        assertEquals(9, neighbors.length);
    }

    @Test
    void getNeighborGeohashes_containsCenterCell() {
        String center = GeoUtils.encodeGeohash(37.7749, -122.4194, 6);
        String[] neighbors = GeoUtils.getNeighborGeohashes(37.7749, -122.4194, 6);
        boolean found = false;
        for (String n : neighbors) {
            if (n.equals(center)) { found = true; break; }
        }
        assertTrue(found, "Neighbors should contain the center cell");
    }
}
