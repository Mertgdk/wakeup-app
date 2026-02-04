package com.example.wakeup.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.wakeup.AlarmActivity;
import com.example.wakeup.MainActivity;
import com.example.wakeup.R;
import com.example.wakeup.config.AlarmConfig;
import com.example.wakeup.utils.DistanceUtils;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

/**
 * Foreground service for continuous location tracking.
 * Monitors user's distance from destination and triggers alarm when within
 * range.
 */
public class LocationService extends Service {

    private static final String TAG = "LocationService";
    public static final String ACTION_DISTANCE_UPDATE = "com.example.wakeup.ACTION_DISTANCE_UPDATE";
    public static final String EXTRA_DISTANCE = "extra_distance";

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private NotificationManager notificationManager;

    private double destinationLatitude;
    private double destinationLongitude;
    private int triggerDistanceMeters;
    private boolean isAlarmTriggered = false;

    @Override
    public void onCreate() {
        super.onCreate();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        createNotificationChannel();
        initLocationCallback();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        // Handle STOP action from notification
        if ("STOP".equals(intent.getAction())) {
            Log.d(TAG, "Received STOP action from notification");
            stopLocationUpdates();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        // Extract destination from intent
        destinationLatitude = intent.getDoubleExtra(AlarmConfig.EXTRA_DESTINATION_LAT, 0.0);
        destinationLongitude = intent.getDoubleExtra(AlarmConfig.EXTRA_DESTINATION_LNG, 0.0);
        triggerDistanceMeters = intent.getIntExtra(
                AlarmConfig.EXTRA_TRIGGER_DISTANCE,
                AlarmConfig.DEFAULT_TRIGGER_DISTANCE_METERS);

        // Validate destination
        if (!DistanceUtils.isValidCoordinate(destinationLatitude, destinationLongitude)) {
            Log.e(TAG, "Invalid destination coordinates");
            stopSelf();
            return START_NOT_STICKY;
        }

        isAlarmTriggered = false;

        // Start as foreground service
        startForegroundService();

        // Check last known location immediately (in case we are already there)
        checkLastKnownLocation();

        // Start location updates for continuous tracking
        startLocationUpdates();

        return START_STICKY;
    }

    /**
     * Check last known location immediately to trigger alarm if already at
     * destination.
     */
    private void checkLastKnownLocation() {
        if (ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        fusedLocationClient.getLastLocation()
                .addOnSuccessListener(location -> {
                    if (location != null && !isAlarmTriggered) {
                        double currentLat = location.getLatitude();
                        double currentLng = location.getLongitude();

                        float distanceMeters = DistanceUtils.calculateDistanceMeters(
                                currentLat, currentLng,
                                destinationLatitude, destinationLongitude);

                        Log.d(TAG, "Initial distance check: " + distanceMeters + "m");

                        // Update notification immediately
                        updateNotification((int) distanceMeters);

                        if (distanceMeters <= triggerDistanceMeters) {
                            triggerAlarm();
                        }
                    }
                });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopLocationUpdates();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /**
     * Create notification channel for Android O+.
     */
    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                AlarmConfig.NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.notification_channel_description));
        channel.setShowBadge(false);
        notificationManager.createNotificationChannel(channel);

        // High priority channel for alarm
        NotificationChannel alarmChannel = new NotificationChannel(
                AlarmConfig.ALARM_CHANNEL_ID,
                "Alarm",
                NotificationManager.IMPORTANCE_HIGH);
        alarmChannel.setDescription("Wake up alarm notifications");
        alarmChannel.enableVibration(true);
        alarmChannel.setVibrationPattern(AlarmConfig.VIBRATION_PATTERN);
        notificationManager.createNotificationChannel(alarmChannel);
    }

    /**
     * Build and show foreground notification.
     */
    private void startForegroundService() {
        Notification notification = buildNotification(getString(R.string.notification_text_calculating));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    AlarmConfig.FOREGROUND_SERVICE_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(AlarmConfig.FOREGROUND_SERVICE_ID, notification);
        }
    }

    /**
     * Build notification with current distance info.
     */
    private Notification buildNotification(String contentText) {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Stop action
        Intent stopIntent = new Intent(this, LocationService.class);
        stopIntent.setAction("STOP");
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, AlarmConfig.NOTIFICATION_CHANNEL_ID)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(contentText)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(pendingIntent)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                        getString(R.string.stop_tracking), stopPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    /**
     * Update notification with new distance.
     */
    private void updateNotification(int distanceMeters) {
        String text = String.format(getString(R.string.notification_text_format), distanceMeters);
        Notification notification = buildNotification(text);
        notificationManager.notify(AlarmConfig.FOREGROUND_SERVICE_ID, notification);
    }

    /**
     * Initialize location callback.
     */
    private void initLocationCallback() {
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if (locationResult == null || isAlarmTriggered) {
                    return;
                }

                android.location.Location location = locationResult.getLastLocation();
                if (location == null) {
                    return;
                }

                double currentLat = location.getLatitude();
                double currentLng = location.getLongitude();

                // DEBUG: Log current and destination coordinates
                Log.d(TAG, "=== LOCATION DEBUG ===");
                Log.d(TAG, "Current: " + currentLat + ", " + currentLng);
                Log.d(TAG, "Destination: " + destinationLatitude + ", " + destinationLongitude);
                Log.d(TAG, "Location accuracy: " + location.getAccuracy() + "m");
                Log.d(TAG, "Location age: " + (System.currentTimeMillis() - location.getTime()) + "ms");

                float distanceMeters = DistanceUtils.calculateDistanceMeters(
                        currentLat, currentLng,
                        destinationLatitude, destinationLongitude);

                Log.d(TAG, "Distance to destination: " + distanceMeters + "m");

                // Update notification with current distance
                updateNotification((int) distanceMeters);

                // Broadcast distance to UI
                Intent intent = new Intent(ACTION_DISTANCE_UPDATE);
                intent.putExtra(EXTRA_DISTANCE, distanceMeters);
                LocalBroadcastManager.getInstance(getApplicationContext()).sendBroadcast(intent);

                // Check if within trigger distance
                if (distanceMeters <= triggerDistanceMeters) {
                    triggerAlarm();
                }
            }
        };
    }

    /**
     * Start requesting location updates.
     */
    private void startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Location permission not granted");
            stopSelf();
            return;
        }

        LocationRequest locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                AlarmConfig.LOCATION_UPDATE_INTERVAL_MS)
                .setMinUpdateIntervalMillis(AlarmConfig.LOCATION_FASTEST_INTERVAL_MS)
                .setMinUpdateDistanceMeters(AlarmConfig.LOCATION_MIN_DISPLACEMENT_METERS)
                .build();

        fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper());

        Log.d(TAG, "Location updates started");
    }

    /**
     * Stop location updates.
     */
    private void stopLocationUpdates() {
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
            Log.d(TAG, "Location updates stopped");
        }
    }

    /**
     * Trigger alarm and launch AlarmActivity.
     */
    private void triggerAlarm() {
        if (isAlarmTriggered) {
            return;
        }

        isAlarmTriggered = true;
        Log.d(TAG, "ALARM TRIGGERED! Within " + triggerDistanceMeters + "m of destination");

        // Launch alarm activity
        Intent alarmIntent = new Intent(this, AlarmActivity.class);
        alarmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        alarmIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(alarmIntent);

        // Stop the service
        stopSelf();
    }
}
