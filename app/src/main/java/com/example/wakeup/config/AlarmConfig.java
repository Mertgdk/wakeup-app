package com.example.wakeup.config;

/**
 * Configuration constants for the Wake Up app.
 * All magic numbers and strings are centralized here for maintainability.
 */
public final class AlarmConfig {

    private AlarmConfig() {
        // Prevent instantiation
    }

    // ============ Distance Thresholds ============
    /**
     * Default trigger distance in meters.
     * Alarm will trigger when user is within this distance of destination.
     */
    public static final int DEFAULT_TRIGGER_DISTANCE_METERS = 2000;

    /**
     * Minimum allowed trigger distance in meters.
     */
    public static final int MIN_TRIGGER_DISTANCE_METERS = 50;

    /**
     * Maximum allowed trigger distance in meters.
     */
    public static final int MAX_TRIGGER_DISTANCE_METERS = 2000;

    // ============ Location Update Intervals ============
    /**
     * Desired location update interval in milliseconds.
     */
    public static final long LOCATION_UPDATE_INTERVAL_MS = 5000L;

    /**
     * Fastest location update interval in milliseconds.
     */
    public static final long LOCATION_FASTEST_INTERVAL_MS = 3000L;

    /**
     * Minimum displacement in meters to trigger location update.
     * Set to 0 to receive updates even if device is stationary (good for testing).
     */
    public static final float LOCATION_MIN_DISPLACEMENT_METERS = 0f;

    // ============ Service & Notification ============
    /**
     * Foreground service notification ID.
     */
    public static final int FOREGROUND_SERVICE_ID = 1001;

    /**
     * Notification channel ID for location tracking.
     */
    public static final String NOTIFICATION_CHANNEL_ID = "location_tracking_channel";

    /**
     * Notification channel ID for alarm alerts.
     */
    public static final String ALARM_CHANNEL_ID = "alarm_channel";

    // ============ Intent Extras ============
    public static final String EXTRA_DESTINATION_LAT = "extra_destination_latitude";
    public static final String EXTRA_DESTINATION_LNG = "extra_destination_longitude";
    public static final String EXTRA_TRIGGER_DISTANCE = "extra_trigger_distance";

    // ============ SharedPreferences ============
    public static final String PREFS_NAME = "wakeup_prefs";
    public static final String PREF_KEY_DESTINATION_LAT = "pref_destination_lat";
    public static final String PREF_KEY_DESTINATION_LNG = "pref_destination_lng";
    public static final String PREF_KEY_TRIGGER_DISTANCE = "pref_trigger_distance";
    public static final String PREF_KEY_HAS_DESTINATION = "pref_has_destination";

    // ============ Request Codes ============
    public static final int REQUEST_CODE_LOCATION_PERMISSION = 1001;
    public static final int REQUEST_CODE_BACKGROUND_LOCATION = 1002;
    public static final int REQUEST_CODE_NOTIFICATION_PERMISSION = 1003;
    public static final int REQUEST_CODE_SELECT_DESTINATION = 2001;

    // ============ Alarm Configuration ============
    /**
     * Vibration pattern: wait 0ms, vibrate 500ms, wait 200ms, vibrate 500ms
     */
    public static final long[] VIBRATION_PATTERN = { 0, 500, 200, 500, 200, 500 };

    /**
     * Maximum alarm duration in milliseconds before auto-stop.
     */
    public static final long MAX_ALARM_DURATION_MS = 60000L;
}
