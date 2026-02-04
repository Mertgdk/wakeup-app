package com.example.wakeup;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.wakeup.config.AlarmConfig;
import com.example.wakeup.utils.DistanceUtils;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.tasks.CancellationTokenSource;

import android.os.Looper;

/**
 * Activity for selecting destination on Google Maps.
 * User long-presses to place a marker and confirms selection.
 */
public class MapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final String TAG = "MapActivity";
    private static final float DEFAULT_ZOOM = 15f;

    private GoogleMap googleMap;
    private Marker destinationMarker;
    private FusedLocationProviderClient fusedLocationClient;

    private Button buttonConfirm;
    private TextView textInstruction;
    private EditText editSearch;
    private ImageButton buttonSearch;

    private double selectedLatitude = 0.0;
    private double selectedLongitude = 0.0;
    private boolean hasSelection = false;

    // Permission launcher
    private androidx.activity.result.ActivityResultLauncher<String> requestPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Initialize permission launcher
        requestPermissionLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (isGranted) {
                        enableMyLocation();
                        moveToCurrentLocation();
                    } else {
                        Toast.makeText(this, getString(R.string.error_location_permission), Toast.LENGTH_SHORT).show();
                    }
                });

        initViews();
        initMap();
        loadExistingDestination();
    }

    /**
     * Initialize UI views.
     */
    private void initViews() {
        buttonConfirm = findViewById(R.id.button_confirm);
        textInstruction = findViewById(R.id.text_instruction);
        editSearch = findViewById(R.id.edit_search);
        buttonSearch = findViewById(R.id.button_search);

        buttonConfirm.setEnabled(false);
        buttonConfirm.setOnClickListener(v -> confirmDestination());

        // Search button click
        buttonSearch.setOnClickListener(v -> searchLocation());

        // Enter key on keyboard triggers search
        editSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchLocation();
                return true;
            }
            return false;
        });
    }

    /**
     * Initialize Google Map fragment.
     */
    private void initMap() {
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map_fragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }

    /**
     * Load existing destination from intent if available.
     */
    private void loadExistingDestination() {
        Intent intent = getIntent();
        if (intent != null) {
            double lat = intent.getDoubleExtra(AlarmConfig.EXTRA_DESTINATION_LAT, 0.0);
            double lng = intent.getDoubleExtra(AlarmConfig.EXTRA_DESTINATION_LNG, 0.0);

            if (lat != 0.0 || lng != 0.0) {
                selectedLatitude = lat;
                selectedLongitude = lng;
                hasSelection = true;
            }
        }
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        googleMap = map;

        // Enable zoom controls
        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.getUiSettings().setMyLocationButtonEnabled(true);

        // Check permission and enable layer
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            enableMyLocation();
        } else {
            // Request permission
            requestPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        // Set up long click listener for destination selection
        googleMap.setOnMapLongClickListener(this::onMapLongClick);

        // If we have an existing selection, show it
        if (hasSelection) {
            LatLng existingLocation = new LatLng(selectedLatitude, selectedLongitude);
            placeMarker(existingLocation);
            googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(existingLocation, DEFAULT_ZOOM));
        } else {
            // Move to current location
            moveToCurrentLocation();
        }
    }

    /**
     * Enable My Location layer.
     */
    private void enableMyLocation() {
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            googleMap.setMyLocationEnabled(true);
        }
    }

    /**
     * Handle long click on map to place destination marker.
     */
    private void onMapLongClick(LatLng latLng) {
        selectedLatitude = latLng.latitude;
        selectedLongitude = latLng.longitude;
        hasSelection = true;

        placeMarker(latLng);
        buttonConfirm.setEnabled(true);

        Toast.makeText(this,
                String.format("%.4f, %.4f", latLng.latitude, latLng.longitude),
                Toast.LENGTH_SHORT).show();
    }

    /**
     * Place or update destination marker.
     */
    private void placeMarker(LatLng latLng) {
        // Remove existing marker
        if (destinationMarker != null) {
            destinationMarker.remove();
        }

        // Add new marker
        destinationMarker = googleMap.addMarker(new MarkerOptions()
                .position(latLng)
                .title(getString(R.string.select_destination))
                .draggable(true));

        // Set up marker drag listener
        googleMap.setOnMarkerDragListener(new GoogleMap.OnMarkerDragListener() {
            @Override
            public void onMarkerDragStart(@NonNull Marker marker) {
            }

            @Override
            public void onMarkerDrag(@NonNull Marker marker) {
            }

            @Override
            public void onMarkerDragEnd(@NonNull Marker marker) {
                LatLng newPosition = marker.getPosition();
                selectedLatitude = newPosition.latitude;
                selectedLongitude = newPosition.longitude;
            }
        });
    }

    /**
     * Move camera to current location using fresh GPS data.
     */
    private void moveToCurrentLocation() {
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            // Default to a location (Istanbul)
            LatLng defaultLocation = new LatLng(41.0082, 28.9784);
            googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 12f));
            return;
        }

        // Use getCurrentLocation for fresh GPS data instead of stale cache
        CancellationTokenSource cts = new CancellationTokenSource();

        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        LatLng currentLatLng = new LatLng(location.getLatitude(), location.getLongitude());
                        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(currentLatLng, DEFAULT_ZOOM));
                    } else {
                        // Fallback: request single update
                        requestSingleLocationUpdate();
                    }
                })
                .addOnFailureListener(e -> requestSingleLocationUpdate());
    }

    /**
     * Fallback method to get location when getCurrentLocation fails.
     */
    private void requestSingleLocationUpdate() {
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
                .setMaxUpdates(1)
                .build();

        fusedLocationClient.requestLocationUpdates(req, new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult result) {
                fusedLocationClient.removeLocationUpdates(this);
                if (result == null || result.getLastLocation() == null) {
                    // Final fallback: Istanbul
                    LatLng defaultLocation = new LatLng(41.0082, 28.9784);
                    googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 12f));
                    return;
                }

                android.location.Location location = result.getLastLocation();
                LatLng currentLatLng = new LatLng(location.getLatitude(), location.getLongitude());
                googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(currentLatLng, DEFAULT_ZOOM));
            }
        }, Looper.getMainLooper());
    }

    /**
     * Confirm destination selection and return to MainActivity.
     */
    private void confirmDestination() {
        if (!hasSelection) {
            Toast.makeText(this, getString(R.string.error_no_destination), Toast.LENGTH_SHORT).show();
            return;
        }

        Intent resultIntent = new Intent();
        resultIntent.putExtra(AlarmConfig.EXTRA_DESTINATION_LAT, selectedLatitude);
        resultIntent.putExtra(AlarmConfig.EXTRA_DESTINATION_LNG, selectedLongitude);
        setResult(RESULT_OK, resultIntent);
        finish();
    }

    @Override
    public void onBackPressed() {
        setResult(RESULT_CANCELED);
        super.onBackPressed();
    }

    /**
     * Search for a location by name using Geocoder.
     */
    private void searchLocation() {
        String query = editSearch.getText().toString().trim();
        if (query.isEmpty()) {
            Toast.makeText(this, "Lütfen bir konum girin", Toast.LENGTH_SHORT).show();
            return;
        }

        // Hide keyboard
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) {
            imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }

        // Use Geocoder to find location
        Geocoder geocoder = new Geocoder(this, Locale.getDefault());
        try {
            List<Address> addresses = geocoder.getFromLocationName(query, 1);
            if (addresses != null && !addresses.isEmpty()) {
                Address address = addresses.get(0);
                LatLng location = new LatLng(address.getLatitude(), address.getLongitude());

                // Move camera to found location
                googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(location, DEFAULT_ZOOM));

                // Set marker at found location
                placeMarker(location);

                // Update selection
                selectedLatitude = location.latitude;
                selectedLongitude = location.longitude;
                hasSelection = true;
                buttonConfirm.setEnabled(true);

                // Show address in toast
                String foundAddress = address.getAddressLine(0);
                if (foundAddress != null) {
                    Toast.makeText(this, foundAddress, Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "Konum bulunamadı", Toast.LENGTH_SHORT).show();
            }
        } catch (IOException e) {
            Toast.makeText(this, "Arama hatası: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}
