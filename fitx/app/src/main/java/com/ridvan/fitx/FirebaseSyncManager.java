package com.ridvan.fitx;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.concurrent.TimeUnit;

public final class FirebaseSyncManager {

    private static final String TAG =
            "FitXFirebaseSync";

    private static Context appContext;

    private static ConnectivityManager connectivityManager;

    private static ConnectivityManager.NetworkCallback
            networkCallback;

    private static boolean initialized = false;
    private static boolean checkingAccountStatus = false;

    private static final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private FirebaseSyncManager() {
    }

    // =====================================
    // INITIALIZE SYNCHRONIZATION
    // =====================================

    public static synchronized void initialize(
            Context context
    ) {

        if (initialized) {
            return;
        }

        appContext = context.getApplicationContext();

        connectivityManager =
                (ConnectivityManager)
                        appContext.getSystemService(
                                Context.CONNECTIVITY_SERVICE
                        );

        if (connectivityManager == null) {
            return;
        }

        // =====================================
        // MONITOR INTERNET CONNECTIVITY
        // =====================================

        networkCallback =
                new ConnectivityManager.NetworkCallback() {

                    @Override
                    public void onCapabilitiesChanged(
                            @NonNull Network network,
                            @NonNull NetworkCapabilities capabilities
                    ) {

                        boolean hasInternet =

                                capabilities.hasCapability(
                                        NetworkCapabilities
                                                .NET_CAPABILITY_INTERNET
                                )

                                        && capabilities.hasCapability(
                                        NetworkCapabilities
                                                .NET_CAPABILITY_VALIDATED
                                );

                        if (hasInternet) {

                            requestSynchronization();
                        }
                    }
                };

        try {

            connectivityManager
                    .registerDefaultNetworkCallback(
                            networkCallback
                    );

            initialized = true;

            Log.d(
                    TAG,
                    "Synchronization manager initialized"
            );

        } catch (RuntimeException exception) {

            networkCallback = null;

            Log.e(
                    TAG,
                    "Unable to register network callback",
                    exception
            );
        }
    }

    // =====================================
    // REQUEST SYNCHRONIZATION
    // =====================================

    public static void requestSynchronization() {

        mainHandler.removeCallbacks(syncRunnable);

        mainHandler.postDelayed(
                syncRunnable,
                1000
        );
    }

    // =====================================
    // SYNCHRONIZATION RUNNABLE
    // =====================================

    private static final Runnable syncRunnable =
            FirebaseSyncManager::synchronize;

    // =====================================
    // SYNCHRONIZE CURRENT ACCOUNT
    // =====================================

// =====================================
// SYNCHRONIZE CURRENT ACCOUNT
// =====================================

    private static void synchronize() {

        Context app = appContext;

        if (app == null || checkingAccountStatus) {

            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            return;
        }

        final String uid = user.getUid();

        if (AccountDeletionState.isDeleting(app, uid)) {

            return;
        }

        if (!OnboardingPreferences.isCompleted(app)) {

            return;
        }

        if (!NetworkUtils.hasInternet(app)) {

            return;
        }

        checkingAccountStatus = true;

        AccountDeletionManager
                .checkServerDeletionState(app, uid)

                .addOnCompleteListener(task -> {

                    checkingAccountStatus = false;

                    FirebaseUser currentUser =
                            FirebaseAuth.getInstance()
                                    .getCurrentUser();

                    if (appContext == null
                            || currentUser == null
                            || !uid.equals(
                            currentUser.getUid()
                    )) {

                        return;
                    }

                    if (!task.isSuccessful()) {

                        Log.w(
                                TAG,
                                "Unable to verify account status",
                                task.getException()
                        );

                        return;
                    }

                    if (Boolean.TRUE.equals(
                            task.getResult()
                    ) || AccountDeletionState.isDeleting(
                            app,
                            uid
                    )) {

                        DailyReminderScheduler
                                .onUserLogout(app);

                        ActivityCaloriesManager
                                .resetForAccountChange();

                        shutdown();

                        return;
                    }

                    // ACCOUNT VERIFIED AS ACTIVE

                    FirebaseProfileManager
                            .syncProfile(app);

                    FirebaseLeaderboardManager
                            .syncLeaderboard(app);
                });
    }
    // =====================================
    // RELEASE NETWORK MONITOR
    // =====================================

    public static synchronized void shutdown() {

        mainHandler.removeCallbacks(syncRunnable);

        if (initialized
                && connectivityManager != null
                && networkCallback != null) {

            try {

                connectivityManager
                        .unregisterNetworkCallback(
                                networkCallback
                        );

            } catch (RuntimeException exception) {

                Log.w(
                        TAG,
                        "Unable to unregister network callback",
                        exception
                );
            }
        }

        initialized = false;

        networkCallback = null;

        connectivityManager = null;

        appContext = null;
    }
    // =====================================
// PAUSE AND DRAIN SYNC BEFORE DELETION
// =====================================

    static Task<Void> prepareForAccountDeletion(
            Context context,
            String uid) {

        Context app = context.getApplicationContext();

        // REQUIRE MAIN THREAD

        if (Looper.myLooper() != Looper.getMainLooper()) {

            return Tasks.forException(
                    new IllegalStateException(
                            "Deletion preparation must run on the main thread"
                    )
            );
        }

        // VERIFY ACCOUNT OWNERSHIP

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null
                || !user.isEmailVerified()
                || uid == null
                || !uid.equals(user.getUid())) {

            return Tasks.forException(
                    new IllegalStateException(
                            "Invalid account for deletion"
                    )
            );
        }

        // PERSIST DELETION STATE

        if (!AccountDeletionState.beginDeletion(app, uid)) {

            return Tasks.forException(
                    new IllegalStateException(
                            "Unable to save account deletion state"
                    )
            );
        }

        // STOP AUTOMATIC SYNCHRONIZATION

        shutdown();

        // WAIT FOR ACTIVE SYNC METHODS TO FINISH
        // SUBMITTING ANY ALREADY-STARTED WRITES

        synchronized (FirebaseProfileManager.class) {
            // Synchronization barrier.
        }

        synchronized (FirebaseLeaderboardManager.class) {
            // Synchronization barrier.
        }

        // WAIT FOR EXISTING FIRESTORE WRITES
        return Tasks.withTimeout(

                        FirebaseFirestore.getInstance()
                                .waitForPendingWrites(),

                        30L,

                        TimeUnit.SECONDS
                )

                .continueWithTask(task -> {

                    if (!task.isSuccessful()) {

                        Exception error = task.getException();

                        return Tasks.<Void>forException(
                                error != null
                                        ? error
                                        : new IllegalStateException(
                                        "Pending synchronization failed"
                                )
                        );
                    }

                    FirebaseUser currentUser =
                            FirebaseAuth.getInstance()
                                    .getCurrentUser();

                    if (currentUser == null
                            || !uid.equals(currentUser.getUid())
                            || !AccountDeletionState.isDeleting(
                            app,
                            uid
                    )) {

                        return Tasks.<Void>forException(
                                new IllegalStateException(
                                        "Account changed during deletion preparation"
                                )
                        );
                    }

                    return Tasks.<Void>forResult(null);
                });
    }
}