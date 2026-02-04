package com.example.wakeup;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.example.wakeup.config.AlarmConfig;

/**
 * Full-screen alarm activity that wakes the user.
 * Shows over lock screen with sound and vibration.
 */
public class AlarmActivity extends AppCompatActivity {

    private static final String TAG = "AlarmActivity";

    private MediaPlayer mediaPlayer;
    private Vibrator vibrator;
    private Handler autoStopHandler;
    private Runnable autoStopRunnable;

    private Button buttonStopAlarm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Show over lock screen
        setupWindowFlags();

        setContentView(R.layout.activity_alarm);

        // Handle back press
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Prevent accidental dismissal with back button
                // User must press the stop button
            }
        });

        initViews();
        startAlarm();
        setupAutoStop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopAlarm();
        cancelAutoStop();
    }

    /**
     * Setup window flags to show over lock screen and wake device.
     */
    @SuppressWarnings("deprecation")
    private void setupWindowFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }

        // Full screen immersive mode

        // Full screen immersive mode
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                        View.SYSTEM_UI_FLAG_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }

    /**
     * Initialize UI views.
     */
    private void initViews() {
        buttonStopAlarm = findViewById(R.id.button_stop_alarm);
        // Titles are static in XML, but we reference them here if we ever need to
        // change them dynamically.
        // Currently unused fields removed to satisfy linter.
        // TextView textAlarmTitle = findViewById(R.id.text_alarm_title);
        // TextView textAlarmSubtitle = findViewById(R.id.text_alarm_subtitle);

        buttonStopAlarm.setOnClickListener(v -> {
            stopAlarm();
            finish();
        });
    }

    /**
     * Start alarm sound and vibration.
     */
    private void startAlarm() {
        playAlarmSound();
        startVibration();
    }

    /**
     * Play alarm sound using system alarm ringtone.
     */
    private void playAlarmSound() {
        try {
            // Get default alarm sound
            Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (alarmUri == null) {
                alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            }
            if (alarmUri == null) {
                alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            }

            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(this, alarmUri);

            AudioAttributes audioAttributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            mediaPlayer.setAudioAttributes(audioAttributes);

            // Set volume to max
            AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            int maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0);

            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();
            mediaPlayer.start();

            Log.d(TAG, "Alarm sound started");
        } catch (Exception e) {
            Log.e(TAG, "Error playing alarm sound: " + e.getMessage());
        }
    }

    /**
     * Start vibration pattern.
     */
    private void startVibration() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vibratorManager = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = vibratorManager.getDefaultVibrator();
            } else {
                vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            }

            if (vibrator != null && vibrator.hasVibrator()) {
                VibrationEffect vibrationEffect = VibrationEffect.createWaveform(
                        AlarmConfig.VIBRATION_PATTERN, 0); // 0 = repeat from start
                vibrator.vibrate(vibrationEffect);

                Log.d(TAG, "Vibration started");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error starting vibration: " + e.getMessage());
        }
    }

    /**
     * Stop alarm sound and vibration.
     */
    private void stopAlarm() {
        // Stop sound
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
                Log.d(TAG, "Alarm sound stopped");
            } catch (Exception e) {
                Log.e(TAG, "Error stopping media player: " + e.getMessage());
            }
        }

        // Stop vibration
        if (vibrator != null) {
            try {
                vibrator.cancel();
                vibrator = null;
                Log.d(TAG, "Vibration stopped");
            } catch (Exception e) {
                Log.e(TAG, "Error stopping vibration: " + e.getMessage());
            }
        }
    }

    /**
     * Setup auto-stop after maximum duration.
     */
    private void setupAutoStop() {
        autoStopHandler = new Handler(Looper.getMainLooper());
        autoStopRunnable = () -> {
            Log.d(TAG, "Auto-stopping alarm after timeout");
            stopAlarm();
            finish();
        };
        autoStopHandler.postDelayed(autoStopRunnable, AlarmConfig.MAX_ALARM_DURATION_MS);
    }

    /**
     * Cancel auto-stop handler.
     */
    private void cancelAutoStop() {
        if (autoStopHandler != null && autoStopRunnable != null) {
            autoStopHandler.removeCallbacks(autoStopRunnable);
        }
    }

}
