package com.ridvan.fitx;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class StepTrackingService extends Service {

    private static final String TAG =
            "FitXStepService";

    private static final String CHANNEL_ID =
            "fitx_step_tracking";

    private static final int NOTIFICATION_ID =
            4101;

    public static final String ACTION_START =
            "com.ridvan.fitx.START_STEP_TRACKING";

    private ActivityStepTracker stepTracker;

    private String trackingUserUid;

    private FirebaseAuth firebaseAuth;

    private FirebaseAuth.AuthStateListener authListener;

    // =====================================
    // SERVICE INITIALIZATION
    // =====================================

    @Override
    public void onCreate() {

        super.onCreate();

        createNotificationChannel();

        firebaseAuth =
                FirebaseAuth.getInstance();

        authListener = auth -> {

            if (trackingUserUid != null
                    && !isTrackingAccountActive()) {

                stopSensorTracking();

                stopSelf();
            }
        };

        firebaseAuth.addAuthStateListener(
                authListener
        );
    }

    // =====================================
    // START BACKGROUND TRACKING
    // =====================================

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId) {

        FirebaseUser user =
                firebaseAuth.getCurrentUser();

        // Validate account, onboarding,
        // tracking preference and permissions.

        if (user == null
                || !StepTrackingManager.canTrack(this)) {

            stopSensorTracking();

            stopSelf();

            return START_NOT_STICKY;
        }

        String uid = user.getUid();

        // Prevent reuse of a tracker belonging
        // to another account.

        if (stepTracker != null
                && !uid.equals(trackingUserUid)) {

            stopSensorTracking();
        }

        trackingUserUid = uid;

        try {

            startTrackingForeground();

            // Create only one active sensor tracker.

            if (stepTracker == null) {

                stepTracker =
                        new ActivityStepTracker(this);
            }

            // Validate sensor availability
            // and Physical Activity permission.

            if (!stepTracker.hasSensor()
                    || !stepTracker.hasPermission()) {

                stopSensorTracking();

                stopSelf();

                return START_NOT_STICKY;
            }

            // Prevent duplicate sensor registration.

            if (!stepTracker.isListening()) {

                stepTracker.start(
                        this::onStepsChanged
                );
            }

            // Confirm successful sensor registration.

            if (!stepTracker.isListening()) {

                stopSensorTracking();

                stopSelf();

                return START_NOT_STICKY;
            }

        } catch (RuntimeException exception) {

            Log.w(
                    TAG,
                    "Unable to start background tracking",
                    exception
            );

            stopSensorTracking();

            stopSelf();

            return START_NOT_STICKY;
        }

        // Notify visible screens that
        // tracking has started.

        StepTrackingManager.notifyActivityChanged();

        // Allow Android to restore the service
        // after eligible process termination.

        return START_STICKY;
    }

    // =====================================
    // START FOREGROUND SERVICE
    // =====================================

    private void startTrackingForeground() {

        Notification notification =
                buildNotification();

        if (Build.VERSION.SDK_INT >= 34) {

            startForeground(

                    NOTIFICATION_ID,

                    notification,

                    ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            );

        } else {

            startForeground(

                    NOTIFICATION_ID,

                    notification
            );
        }
    }

    // =====================================
    // SENSOR CALLBACK
    // =====================================

    private void onStepsChanged() {

        // Stop tracking if the account becomes
        // inactive or the user disables tracking.

        if (!isTrackingAccountActive()
                || stepTracker == null
                || !stepTracker.hasPermission()
                || !StepTrackingManager.isTrackingEnabled(this)) {

            stopSensorTracking();

            stopSelf();

            return;
        }

        // ActivityStepTracker has already saved
        // step and calorie information.
        //
        // Notify visible screens without
        // performing duplicate calculations.

        StepTrackingManager.notifyActivityChanged();
    }

    // =====================================
    // VALIDATE ACCOUNT OWNERSHIP
    // =====================================

    private boolean isTrackingAccountActive() {

        return trackingUserUid != null

                && AccountDeletionState.isAccountActive(

                this,

                trackingUserUid
        );
    }

    // =====================================
    // NOTIFICATION CHANNEL
    // =====================================

    private void createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            NotificationChannel channel =
                    new NotificationChannel(

                            CHANNEL_ID,

                            "Activity Tracking",

                            NotificationManager.IMPORTANCE_LOW
                    );

            channel.setDescription(
                    "Background step tracking for FitX"
            );

            channel.enableVibration(false);

            channel.enableLights(false);

            channel.setShowBadge(false);

            NotificationManager manager =
                    getSystemService(
                            NotificationManager.class
                    );

            if (manager != null) {

                manager.createNotificationChannel(
                        channel
                );
            }
        }
    }

    // =====================================
    // MINIMAL FOREGROUND NOTIFICATION
    // =====================================

    private Notification buildNotification() {

        Intent openIntent =
                new Intent(
                        this,
                        AuthActivity.class
                );

        openIntent.setFlags(

                Intent.FLAG_ACTIVITY_NEW_TASK

                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
        );

        PendingIntent openPendingIntent =
                PendingIntent.getActivity(

                        this,

                        4102,

                        openIntent,

                        PendingIntent.FLAG_UPDATE_CURRENT

                                | PendingIntent.FLAG_IMMUTABLE
                );

        return new NotificationCompat.Builder(

                this,

                CHANNEL_ID
        )

                .setSmallIcon(
                        R.drawable.ic_step_tracking
                )

                .setContentTitle(
                        "FitX Activity Tracking"
                )

                .setContentText(
                        "Tracking your daily steps in the background"
                )

                .setContentIntent(
                        openPendingIntent
                )

                .setColor(0xFF53ED8D)

                .setOngoing(true)

                .setOnlyAlertOnce(true)

                .setSilent(true)

                .setShowWhen(false)

                .setPriority(
                        NotificationCompat.PRIORITY_LOW
                )

                .setVisibility(
                        NotificationCompat.VISIBILITY_PRIVATE
                )

                .build();
    }

    // =====================================
    // STOP SENSOR TRACKING
    // =====================================

    private void stopSensorTracking() {

        if (stepTracker != null) {

            stepTracker.stop();

            stepTracker = null;
        }

        trackingUserUid = null;
    }

    // =====================================
    // SERVICE CLEANUP
    // =====================================

    @Override
    public void onDestroy() {

        if (firebaseAuth != null
                && authListener != null) {

            firebaseAuth.removeAuthStateListener(
                    authListener
            );

            authListener = null;
        }

        stopSensorTracking();

        stopForeground(
                STOP_FOREGROUND_REMOVE
        );

        StepTrackingManager.notifyActivityChanged();

        super.onDestroy();
    }

    // =====================================
    // BINDING NOT REQUIRED
    // =====================================

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {

        return null;
    }
}