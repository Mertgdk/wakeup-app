package com.example.wakeup.utils;

import android.location.Location;

/**
 * Utility class for distance calculations.
 * Uses Android's built-in Location.distanceBetween for accurate results.
 */
public final class DistanceUtils {

    private DistanceUtils() {
        // Prevent instantiation
    }

    /**
     * Calculate distance between two geographic coordinates.
     *
     * @param lat1 Latitude of first point
     * @param lng1 Longitude of first point
     * @param lat2 Latitude of second point
     * @param lng2 Longitude of second point
     * @return Distance in meters
     */
    public static float calculateDistanceMeters(double lat1, double lng1, double lat2, double lng2) {
        float[] results = new float[1];
        Location.distanceBetween(lat1, lng1, lat2, lng2, results);
        return results[0];
    }

    /**
     * Check if current location is within trigger distance of destination.
     *
     * @param currentLat            Current latitude
     * @param currentLng            Current longitude
     * @param destinationLat        Destination latitude
     * @param destinationLng        Destination longitude
     * @param triggerDistanceMeters Trigger distance threshold in meters
     * @return true if within trigger distance
     */
    public static boolean isWithinTriggerDistance(
            double currentLat,
            double currentLng,
            double destinationLat,
            double destinationLng,
            int triggerDistanceMeters) {

        float distance = calculateDistanceMeters(
                currentLat, currentLng,
                destinationLat, destinationLng);

        return distance <= triggerDistanceMeters;
    }

    /**
     * Format distance for display.
     *
     * @param distanceMeters Distance in meters
     * @return Formatted string (e.g., "500m" or "1.2km")
     */
    public static String formatDistance(float distanceMeters) {
        if (distanceMeters < 1000) {
            return String.format("%.0fm", distanceMeters);
        } else {
            return String.format("%.1fkm", distanceMeters / 1000);
        }
    }

    /**
     * Validate coordinates are within valid ranges.
     *
     * @param latitude  Latitude to validate (-90 to 90)
     * @param longitude Longitude to validate (-180 to 180)
     * @return true if coordinates are valid
     */
    public static boolean isValidCoordinate(double latitude, double longitude) {
        boolean validLat = latitude >= -90.0 && latitude <= 90.0;
        boolean validLng = longitude >= -180.0 && longitude <= 180.0;
        boolean notZero = !(latitude == 0.0 && longitude == 0.0);
        return validLat && validLng && notZero;
    }
}
