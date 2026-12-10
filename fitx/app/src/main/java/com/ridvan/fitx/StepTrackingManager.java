package com.ridvan.fitx;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;
import android.os.Handler;
import android.os.Looper;

import java.util.HashSet;
import java.util.Set;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
public final class StepTrackingManager {

    private static final String TAG =
            "FitXStepManager";
    private static final Handler MAIN_HANDLER =
            new Handler(Looper.getMainLooper());

    private static final Set<Runnable> ACTIVITY_LISTENERS =
            new HashSet<>();

    private static boolean updateScheduled = false;
    private static final String PREFS_NAME =
            "fitx_step_tracking_settings";

    private static final String KEY_TRACKING_ENABLED =
            "tracking_enabled";

    private StepTrackingManager() {

    }

    // =====================================
    // CHECK ACTIVITY PERMISSION
    // =====================================

    public static boolean hasPermission(
            Context context) {

        if (Build.VERSION.SDK_INT < 29) {

            return true;
        }

        return ContextCompat.checkSelfPermission(

                context,

                Manifest.permission.ACTIVITY_RECOGNITION

        ) == PackageManager.PERMISSION_GRANTED;
    }

    // =====================================
    // CHECK HARDWARE AVAILABILITY
    // =====================================

    public static boolean hasStepSensor(
            Context context) {

        SensorManager manager =
                (SensorManager)
                        context.getSystemService(
                                Context.SENSOR_SERVICE
                        );

        return manager != null

                && manager.getDefaultSensor(
                Sensor.TYPE_STEP_COUNTER
        ) != null;
    }

    // =====================================
    // CHECK TRACKING REQUIREMENTS
    // =====================================

    public static boolean canTrack(
            Context context) {

        return AccountDeletionState
                .isCurrentAccountActive(context)

                && OnboardingPreferences.isCompleted(
                context
        )

                && isTrackingEnabled(context)

                && hasPermission(context)

                && hasStepSensor(context);
    }

    // =====================================
    // START TRACKING SERVICE
    // =====================================

    public static boolean start(
            Context context) {

        Context app =
                context.getApplicationContext();

        if (!canTrack(app)) {

            return false;
        }

        Intent intent =
                new Intent(
                        app,
                        StepTrackingService.class
                );

        intent.setAction(
                StepTrackingService.ACTION_START
        );

        try {

            ContextCompat.startForegroundService(
                    app,
                    intent
            );

            return true;

        } catch (RuntimeException exception) {

            Log.w(

                    TAG,

                    "Background tracking start rejected",

                    exception
            );

            return false;
        }
    }

    // =====================================
    // STOP TRACKING SERVICE
    // =====================================

    public static void stop(
            Context context) {

        Context app =
                context.getApplicationContext();

        Intent intent =
                new Intent(
                        app,
                        StepTrackingService.class
                );

        app.stopService(intent);
    }
    // =====================================
// REGISTER ACTIVITY UPDATE LISTENER
// =====================================

    public static void addActivityListener(
            Runnable listener) {

        if (listener == null) {

            return;
        }

        MAIN_HANDLER.post(() ->
                ACTIVITY_LISTENERS.add(listener)
        );
    }


// =====================================
// REMOVE ACTIVITY UPDATE LISTENER
// =====================================

    public static void removeActivityListener(
            Runnable listener) {

        if (listener == null) {

            return;
        }

        MAIN_HANDLER.post(() ->
                ACTIVITY_LISTENERS.remove(listener)
        );
    }


// =====================================
// NOTIFY VISIBLE SCREENS
// =====================================

    static void notifyActivityChanged() {

        MAIN_HANDLER.post(() -> {

            if (ACTIVITY_LISTENERS.isEmpty()
                    || updateScheduled) {

                return;
            }

            updateScheduled = true;

            MAIN_HANDLER.postDelayed(() -> {

                updateScheduled = false;

                Set<Runnable> listeners =
                        new HashSet<>(
                                ACTIVITY_LISTENERS
                        );

                for (Runnable listener : listeners) {

                    listener.run();
                }

            }, 1000L);
        });
    }
    // =====================================
// BACKGROUND TRACKING PREFERENCE
// =====================================

    public static boolean isTrackingEnabled(
            Context context) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null
                || !AccountDeletionState.isAccountActive(
                context,
                user.getUid()
        )) {

            return false;
        }

        return UserStorage.getPreferencesForUser(
                context,
                PREFS_NAME,
                user.getUid()

        ).getBoolean(
                KEY_TRACKING_ENABLED,
                true
        );
    }


// =====================================
// ENABLE OR DISABLE TRACKING
// =====================================

    public static boolean setTrackingEnabled(
            Context context,
            boolean enabled) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null
                || !AccountDeletionState.isAccountActive(
                context,
                user.getUid()
        )) {

            return false;
        }

        boolean saved =
                UserStorage.getPreferencesForUser(
                                context,
                                PREFS_NAME,
                                user.getUid()

                        ).edit()

                        .putBoolean(
                                KEY_TRACKING_ENABLED,
                                enabled
                        )

                        .commit();

        if (!saved) {

            return false;
        }

        if (enabled) {

            start(context);

        } else {

            stop(context);
        }

        notifyActivityChanged();

        return true;
    }
}