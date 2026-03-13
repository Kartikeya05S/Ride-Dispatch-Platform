package com.ridedispatch.engine;

/**
 * Geospatial utility functions: Haversine distance and base-32 geohash encoding.
 */
public final class GeoUtils {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double AVG_SPEED_KMH = 30.0; // city driving average
    private static final String BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";

    private GeoUtils() {}

    /**
     * Calculate distance between two points using the Haversine formula.
     * @return distance in kilometers
     */
    public static double haversineDistance(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                   Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                   Math.sin(dLng / 2) * Math.sin(dLng / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /**
     * Estimate ETA in minutes based on straight-line distance.
     * Uses a 1.4x multiplier to approximate road distance from straight-line.
     */
    public static int estimateEtaMinutes(double distanceKm) {
        double roadDistance = distanceKm * 1.4;
        return Math.max(1, (int) Math.round((roadDistance / AVG_SPEED_KMH) * 60));
    }

    /**
     * Encode latitude/longitude into a standard base-32 geohash string.
     *
     * Precision guide:
     *   1 → ~5000km, 2 → ~1250km, 3 → ~156km, 4 → ~39km,
     *   5 → ~4.9km, 6 → ~1.2km, 7 → ~153m, 8 → ~38m
     *
     * @param lat       latitude  (-90 to 90)
     * @param lng       longitude (-180 to 180)
     * @param precision number of base-32 characters (1–12)
     * @return geohash string of the requested precision
     */
    public static String encodeGeohash(double lat, double lng, int precision) {
        double minLat = -90.0, maxLat = 90.0;
        double minLng = -180.0, maxLng = 180.0;
        boolean isLng = true;
        int bit = 0;
        int hashValue = 0;
        StringBuilder geohash = new StringBuilder();

        while (geohash.length() < precision) {
            if (isLng) {
                double mid = (minLng + maxLng) / 2;
                if (lng >= mid) {
                    hashValue |= (1 << (4 - bit));
                    minLng = mid;
                } else {
                    maxLng = mid;
                }
            } else {
                double mid = (minLat + maxLat) / 2;
                if (lat >= mid) {
                    hashValue |= (1 << (4 - bit));
                    minLat = mid;
                } else {
                    maxLat = mid;
                }
            }
            isLng = !isLng;
            bit++;

            if (bit == 5) {
                geohash.append(BASE32.charAt(hashValue));
                bit = 0;
                hashValue = 0;
            }
        }
        return geohash.toString();
    }

    /**
     * Get all neighboring geohash prefixes (including self) for a given position.
     * Returns 9 geohash strings (the cell + 8 neighbors) at the given precision.
     * Useful for zone-based queries where you need to cover boundary overlap.
     */
    public static String[] getNeighborGeohashes(double lat, double lng, int precision) {
        // Approximate cell dimensions for offset calculation
        double latStep = 180.0 / Math.pow(2, (precision * 5) / 2);
        double lngStep = 360.0 / Math.pow(2, (precision * 5 + 1) / 2);

        String[] neighbors = new String[9];
        int idx = 0;
        for (int dLat = -1; dLat <= 1; dLat++) {
            for (int dLng = -1; dLng <= 1; dLng++) {
                double offsetLat = lat + dLat * latStep;
                double offsetLng = lng + dLng * lngStep;
                // Clamp values
                offsetLat = Math.max(-89.999, Math.min(89.999, offsetLat));
                offsetLng = Math.max(-179.999, Math.min(179.999, offsetLng));
                neighbors[idx++] = encodeGeohash(offsetLat, offsetLng, precision);
            }
        }
        return neighbors;
    }
}
