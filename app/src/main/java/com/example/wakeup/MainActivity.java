package com.example.wakeup;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import com.example.wakeup.config.AlarmConfig;
import com.example.wakeup.service.LocationService;
import com.example.wakeup.utils.DistanceUtils;

/**
 * Main entry point of the Wake Up app.
 * Allows user to select destination, start/stop tracking.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    // UI Elements
    private Button buttonSelectDestination;
    private Button buttonStartTracking;
    private Button buttonStopTracking;
    private TextView textDestination;
    private TextView textStatus;
    private TextView textCurrentDistance;
    private Button buttonTestAlarm;
    private View statusIndicator;

    // State
    private double destinationLatitude;
    private double destinationLongitude;
    private boolean hasDestination = false;
    private boolean isTracking = false;

    // Activity Result Launcher for Map Activity
    private ActivityResultLauncher<Intent> mapActivityLauncher;

    // Permission Launchers
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private ActivityResultLauncher<String> backgroundLocationLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    private BroadcastReceiver distanceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (LocationService.ACTION_DISTANCE_UPDATE.equals(intent.getAction())) {
                float distance = intent.getFloatExtra(LocationService.EXTRA_DISTANCE, -1f);
                updateDistanceUI(distance);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        initActivityLaunchers();
        loadSavedDestination();
        updateUI();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Check if service is still running
        updateUI();

        LocalBroadcastManager.getInstance(this).registerReceiver(
                distanceReceiver,
                new IntentFilter(LocationService.ACTION_DISTANCE_UPDATE));
    }

    @Override
    protected void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(this).unregisterReceiver(distanceReceiver);
    }

    /**
     * Initialize UI views.
     */
    private void initViews() {
        buttonSelectDestination = findViewById(R.id.button_select_destination);
        buttonStartTracking = findViewById(R.id.button_start_tracking);
        buttonStopTracking = findViewById(R.id.button_stop_tracking);
        textDestination = findViewById(R.id.text_destination);
        textStatus = findViewById(R.id.text_status);
        textCurrentDistance = findViewById(R.id.text_current_distance);
        buttonTestAlarm = findViewById(R.id.button_test_alarm);
        statusIndicator = findViewById(R.id.status_indicator);

        buttonTestAlarm.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, AlarmActivity.class);
            startActivity(intent);
        });

        buttonSelectDestination.setOnClickListener(v -> onSelectDestinationClick());
        buttonStartTracking.setOnClickListener(v -> onStartTrackingClick());
        buttonStopTracking.setOnClickListener(v -> onStopTrackingClick());
    }

    /**
     * Initialize activity result launchers.
     */
    private void initActivityLaunchers() {
        // Map activity launcher
        mapActivityLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        destinationLatitude = data.getDoubleExtra(AlarmConfig.EXTRA_DESTINATION_LAT, 0.0);
                        destinationLongitude = data.getDoubleExtra(AlarmConfig.EXTRA_DESTINATION_LNG, 0.0);

                        if (DistanceUtils.isValidCoordinate(destinationLatitude, destinationLongitude)) {
                            hasDestination = true;
                            saveDestination();
                            updateUI();

                            // If tracking is active, update the service with new destination
                            if (isTracking) {
                                startTracking();
                                Toast.makeText(this, "Destination updated in running service", Toast.LENGTH_SHORT)
                                        .show();
                            } else {
                                Toast.makeText(this, getString(R.string.confirm_destination), Toast.LENGTH_SHORT)
                                        .show();
                            }
                        }
                    }
                });

        // Location permission launcher
        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    Boolean fineLocation = result.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false);
                    Boolean coarseLocation = result.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false);

                    if (Boolean.TRUE.equals(fineLocation) || Boolean.TRUE.equals(coarseLocation)) {
                        // Now request background location
                        requestBackgroundLocationPermission();
                    } else {
                        Toast.makeText(this, getString(R.string.error_location_permission), Toast.LENGTH_LONG).show();
                    }
                });

        // Background location permission launcher
        backgroundLocationLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (isGranted) {
                        requestNotificationPermission();
                    } else {
                        showBackgroundLocationRationale();
                    }
                });

        // Notification permission launcher
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (isGranted) {
                        checkBatteryOptimization();
                    } else {
                        // Still proceed, notifications aren't mandatory
                        checkBatteryOptimization();
                    }
                });
    }

    /**
     * Handle select destination button click.
     */
    private void onSelectDestinationClick() {
        Intent intent = new Intent(this, MapActivity.class);
        if (hasDestination) {
            intent.putExtra(AlarmConfig.EXTRA_DESTINATION_LAT, destinationLatitude);
            intent.putExtra(AlarmConfig.EXTRA_DESTINATION_LNG, destinationLongitude);
        }
        mapActivityLauncher.launch(intent);
    }

    /**
     * Handle start tracking button click.
     */
    private void onStartTrackingClick() {
        if (!hasDestination) {
            Toast.makeText(this, getString(R.string.error_no_destination), Toast.LENGTH_SHORT).show();
            return;
        }

        // Check and request permissions
        if (checkLocationPermissions()) {
            startTracking();
        } else {
            requestLocationPermissions();
        }
    }

    /**
     * Handle stop tracking button click.
     */
    private void onStopTrackingClick() {
        stopTracking();
    }

    /**
     * Check if location permissions are granted.
     */
    private boolean checkLocationPermissions() {
        boolean fineLocation = ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean backgroundLocation = ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;

        return fineLocation && backgroundLocation;
    }

    /**
     * Request location permissions.
     */
    private void requestLocationPermissions() {
        locationPermissionLauncher.launch(new String[] {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    /**
     * Request background location permission.
     */
    private void requestBackgroundLocationPermission() {
        // Background location permission is only needed for Android 10 (API 29) and
        // above
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermission();
                return;
            }

            // Show rationale first
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.permission_background_title))
                    .setMessage(getString(R.string.permission_background_message))
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            // For Android 9 and below, background location is granted with FINE_LOCATION
            requestNotificationPermission();
        }
    }

    /**
     * Show rationale for background location.
     */
    private void showBackgroundLocationRationale() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.permission_background_title))
                    .setMessage(getString(R.string.permission_background_message))
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        // Open app settings
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }
    }

    /**
     * Request notification permission (Android 13+).
     */
    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                return;
            }
        }
        checkBatteryOptimization();
    }

    /**
     * Check and request battery optimization exemption.
     */
    private void checkBatteryOptimization() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.battery_optimization_title))
                    .setMessage(getString(R.string.battery_optimization_message))
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    })
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> {
                        startTracking();
                    })
                    .show();
        } else {
            startTracking();
        }
    }

    /**
     * Start the location tracking service.
     */
    private void startTracking() {
        Intent serviceIntent = new Intent(this, LocationService.class);
        serviceIntent.putExtra(AlarmConfig.EXTRA_DESTINATION_LAT, destinationLatitude);
        serviceIntent.putExtra(AlarmConfig.EXTRA_DESTINATION_LNG, destinationLongitude);
        serviceIntent.putExtra(AlarmConfig.EXTRA_TRIGGER_DISTANCE, AlarmConfig.DEFAULT_TRIGGER_DISTANCE_METERS);

        ContextCompat.startForegroundService(this, serviceIntent);
        isTracking = true;
        updateUI();

        Log.d(TAG, "Tracking started for destination: " + destinationLatitude + ", " + destinationLongitude);
    }

    /**
     * Stop the location tracking service.
     */
    private void stopTracking() {
        Intent serviceIntent = new Intent(this, LocationService.class);
        stopService(serviceIntent);
        isTracking = false;
        updateUI();

        Log.d(TAG, "Tracking stopped");
    }

    /**
     * Update UI based on current state.
     */
    private void updateUI() {
        // Update destination text
        if (hasDestination) {
            String destText = String.format(getString(R.string.destination_format),
                    destinationLatitude, destinationLongitude);
            textDestination.setText(destText);
            textDestination.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        } else {
            textDestination.setText(getString(R.string.no_destination_selected));
            textDestination.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }

        // Update status
        if (isTracking) {
            textStatus.setText(getString(R.string.tracking_status_active));
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_active_text));
            statusIndicator.setBackgroundResource(R.drawable.status_badge_active);
            buttonStartTracking.setEnabled(false);
            buttonStopTracking.setEnabled(true);

            // Dim start button, highlight stop button
            buttonStartTracking.setAlpha(0.5f);
            buttonStopTracking.setAlpha(1.0f);
        } else {
            textStatus.setText(getString(R.string.tracking_status_idle));
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ready_text));
            statusIndicator.setBackgroundResource(R.drawable.status_badge_idle);
            buttonStartTracking.setEnabled(hasDestination);
            buttonStopTracking.setEnabled(false);

            // Highlight start button if ready
            buttonStartTracking.setAlpha(hasDestination ? 1.0f : 0.5f);
            buttonStopTracking.setAlpha(0.5f);
        }
    }

    /**
     * Save destination to SharedPreferences.
     */
    private void saveDestination() {
        SharedPreferences prefs = getSharedPreferences(AlarmConfig.PREFS_NAME, MODE_PRIVATE);
        prefs.edit()
                .putFloat(AlarmConfig.PREF_KEY_DESTINATION_LAT, (float) destinationLatitude)
                .putFloat(AlarmConfig.PREF_KEY_DESTINATION_LNG, (float) destinationLongitude)
                .putBoolean(AlarmConfig.PREF_KEY_HAS_DESTINATION, true)
                .apply();
    }

    /**
     * Load saved destination from SharedPreferences.
     */
    private void loadSavedDestination() {
        SharedPreferences prefs = getSharedPreferences(AlarmConfig.PREFS_NAME, MODE_PRIVATE);
        hasDestination = prefs.getBoolean(AlarmConfig.PREF_KEY_HAS_DESTINATION, false);
        if (hasDestination) {
            destinationLatitude = prefs.getFloat(AlarmConfig.PREF_KEY_DESTINATION_LAT, 0f);
            destinationLongitude = prefs.getFloat(AlarmConfig.PREF_KEY_DESTINATION_LNG, 0f);
        }
    }

    private void updateDistanceUI(float distance) {
        if (distance < 0) {
            textCurrentDistance.setText("Waiting for location...");
        } else {
            textCurrentDistance.setText(String.format("%.0f m", distance));
        }
    }
}