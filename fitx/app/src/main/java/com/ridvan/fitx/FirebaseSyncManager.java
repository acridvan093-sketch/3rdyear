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

public final class FirebaseSyncManager {

    private static final String TAG =
            "FitXFirebaseSync";

    private static Context appContext;

    private static ConnectivityManager connectivityManager;

    private static ConnectivityManager.NetworkCallback
            networkCallback;

    private static boolean initialized = false;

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

    private static void synchronize() {

        if (appContext == null) {
            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null || !user.isEmailVerified()) {
            return;
        }

        if (!OnboardingPreferences.isCompleted(
                appContext
        )) {
            return;
        }

        Log.d(
                TAG,
                "Checking pending synchronization"
        );

        // PUBLIC PROFILE

        // PUBLIC PROFILE

        FirebaseProfileManager.syncProfile(
                appContext
        );

// WEEKLY LEADERBOARD

        FirebaseLeaderboardManager.syncLeaderboard(
                appContext
        );

        // WEEKLY LEADERBOARD
        // Will be connected in the next phase.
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
}