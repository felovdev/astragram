package com.astragram.core.tasks;

/**
 * Small geofence helpers: great-circle distance (haversine), point-in-circle test and
 * enter/exit transition classification. Pure math, no platform location APIs.
 */
public final class Geofence {

    /** Mean Earth radius in meters (IUGG). */
    public static final double EARTH_RADIUS_M = 6371000d;

    public static final int TRANSITION_NONE = 0;
    public static final int TRANSITION_ENTER = 1;
    public static final int TRANSITION_EXIT = -1;

    private Geofence() {
    }

    /**
     * Haversine distance in meters. Returns {@link Double#NaN} for invalid coordinates
     * (out-of-range latitude, non-finite input).
     */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        if (!isValidCoordinate(lat1, lon1) || !isValidCoordinate(lat2, lon2)) {
            return Double.NaN;
        }
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2d) * Math.sin(dLat / 2d)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2d) * Math.sin(dLon / 2d);
        double c = 2d * Math.atan2(Math.sqrt(a), Math.sqrt(1d - a));
        return EARTH_RADIUS_M * c;
    }

    /** {@code true} when the point is inside the circle (boundary counts as inside). */
    public static boolean contains(double lat, double lon, double centerLat, double centerLon,
                                   double radiusM) {
        if (!(radiusM > 0d) || Double.isNaN(radiusM) || Double.isInfinite(radiusM)) {
            return false;
        }
        double distance = distanceMeters(lat, lon, centerLat, centerLon);
        if (Double.isNaN(distance)) {
            return false;
        }
        return distance <= radiusM;
    }

    /** {@code 1} on enter, {@code -1} on exit, {@code 0} when nothing changed. */
    public static int transition(boolean insideBefore, boolean insideAfter) {
        if (!insideBefore && insideAfter) {
            return TRANSITION_ENTER;
        }
        if (insideBefore && !insideAfter) {
            return TRANSITION_EXIT;
        }
        return TRANSITION_NONE;
    }

    /** {@code true} for a finite, in-range WGS-84 coordinate pair. */
    public static boolean isValidCoordinate(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isInfinite(lat)
                && !Double.isNaN(lon) && !Double.isInfinite(lon)
                && lat >= -90d && lat <= 90d && lon >= -180d && lon <= 180d;
    }
}
