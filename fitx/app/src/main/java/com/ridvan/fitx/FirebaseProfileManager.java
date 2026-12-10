package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class FirebaseProfileManager {

    private static final String TAG =
            "FitXFirebaseProfile";

    private static final String COLLECTION =
            "users";

    private static final String SYNC_PREFS =
            "fitx_profile_sync";

    private static final String KEY_SYNCED_USERNAME =
            "synced_username";

    private static final String KEY_SYNCED_AVATAR =
            "synced_avatar";

    private static final String KEY_SYNCED_LEVEL =
            "synced_level";

    private static final Set<String> activeUploads =
            new HashSet<>();

    private FirebaseProfileManager() {
    }

    // =====================================
    // INTERNET CONNECTION
    // =====================================

    private static boolean hasInternet(Context context) {

        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(
                        Context.CONNECTIVITY_SERVICE
                );

        if (manager == null) {
            return false;
        }

        NetworkCapabilities capabilities =
                manager.getNetworkCapabilities(
                        manager.getActiveNetwork()
                );

        return capabilities != null

                && capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
        )

                && capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_VALIDATED
        );
    }

    // =====================================
    // ACCOUNT VALIDATION
    // =====================================

    private static boolean isCurrentUser(String uid) {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && uid.equals(user.getUid());
    }

    // =====================================
    // SYNCHRONIZE PUBLIC PROFILE
    // =====================================

    public static synchronized void syncProfile(
            Context context
    ) {

        Context app = context.getApplicationContext();

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {
            return;
        }

        final String uid = user.getUid();
        // BLOCK SYNCHRONIZATION DURING ACCOUNT DELETION

        if (AccountDeletionState.isDeleting(app, uid)) {

            Log.d(TAG, "Profile synchronization blocked");

            return;
        }

        if (!OnboardingPreferences.isCompleted(app)) {
            return;
        }

        // =====================================
        // RETRIEVE LOCAL PROFILE
        // =====================================

        SharedPreferences profilePreferences =
                UserStorage.getPreferencesForUser(
                        app,
                        "fitx_profile",
                        uid
                );

        String savedUsername =
                profilePreferences.getString(
                        "username",
                        ""
                );

        if (savedUsername == null) {
            return;
        }

        final String username =
                savedUsername.trim();

        if (username.isEmpty()
                || username.length() > 30
                || UsernameValidator.validate(username) != null) {

            Log.w(TAG, "Invalid username");

            return;
        }

        final String avatarId =
                AvatarPreferences.getSelectedAvatarId(app);

        if (avatarId == null
                || avatarId.isEmpty()
                || avatarId.length() > 50) {

            Log.w(TAG, "Invalid avatar");

            return;
        }

        final long level = Math.max(
                1L,
                LevelManager.calculate(
                        DailyQuestProgress.getTotalXp(app)
                ).level
        );

        // =====================================
        // ACCOUNT-SPECIFIC SYNC STORAGE
        // =====================================

        SharedPreferences syncPreferences =
                UserStorage.getPreferencesForUser(
                        app,
                        SYNC_PREFS,
                        uid
                );

        // =====================================
        // CHANGE DETECTION
        // =====================================

        boolean usernameChanged =
                !username.equals(
                        syncPreferences.getString(
                                KEY_SYNCED_USERNAME,
                                ""
                        )
                );

        boolean avatarChanged =
                !avatarId.equals(
                        syncPreferences.getString(
                                KEY_SYNCED_AVATAR,
                                ""
                        )
                );

        boolean levelChanged =
                level != syncPreferences.getLong(
                        KEY_SYNCED_LEVEL,
                        -1L
                );

        if (!usernameChanged
                && !avatarChanged
                && !levelChanged) {

            Log.d(TAG, "Profile already synchronized");

            return;
        }

        // =====================================
        // OFFLINE HANDLING
        // =====================================

        if (!hasInternet(app)) {

            Log.d(TAG, "Profile changes pending");

            return;
        }

        // =====================================
        // PREVENT SIMULTANEOUS UPLOADS
        // =====================================

        if (activeUploads.contains(uid)) {
            return;
        }
        if (!isCurrentUser(uid)
                || AccountDeletionState.isDeleting(app, uid)) {

            return;
        }

        activeUploads.add(uid);

        // =====================================
        // BUILD PUBLIC DOCUMENT
        // =====================================

        Map<String, Object> profile =
                new HashMap<>();

        profile.put("username", username);

        profile.put("avatarId", avatarId);

        profile.put("level", level);

        profile.put(
                "updatedAt",
                FieldValue.serverTimestamp()
        );

        // =====================================
        // FIRESTORE UPLOAD
        // =====================================

        FirebaseFirestore.getInstance()

                .collection(COLLECTION)

                .document(uid)

                .set(profile)

                .addOnCompleteListener(task -> {

                    synchronized (FirebaseProfileManager.class) {

                        activeUploads.remove(uid);

                        // IGNORE CALLBACKS DURING ACCOUNT DELETION

                        if (AccountDeletionState.isDeleting(app, uid)
                                || !isCurrentUser(uid)) {

                            return;
                        }

                        if (task.isSuccessful()) {

                            syncPreferences.edit()

                                    .putString(
                                            KEY_SYNCED_USERNAME,
                                            username
                                    )

                                    .putString(
                                            KEY_SYNCED_AVATAR,
                                            avatarId
                                    )

                                    .putLong(
                                            KEY_SYNCED_LEVEL,
                                            level
                                    )

                                    .apply();

                            Log.d(
                                    TAG,
                                    "Profile synchronization successful"
                            );

                            // Check for changes made
                            // during the previous upload.

                            if (isCurrentUser(uid)) {

                                syncProfile(app);
                            }

                        } else {

                            Log.e(
                                    TAG,
                                    "Profile synchronization failed",
                                    task.getException()
                            );
                        }
                    }
                });
    }
}