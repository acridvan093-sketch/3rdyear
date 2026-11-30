package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class FirebaseLeaderboardManager {

    private static final String TAG =
            "FitXFirebaseLeaderboard";

    private static final String COLLECTION =
            "leaderboard";

    private static final String SYNC_PREFS =
            "fitx_leaderboard_sync";

    private static final String KEY_USERNAME =
            "synced_username";

    private static final String KEY_AVATAR =
            "synced_avatar";

    private static final String KEY_LEVEL =
            "synced_level";

    private static final String KEY_WEEK =
            "synced_week";

    private static final String KEY_POINTS =
            "synced_points";

    private static final Set<String> activeUploads =
            new HashSet<>();

    private FirebaseLeaderboardManager() {
    }

    // =====================================
    // ACCOUNT VALIDATION
    // =====================================

    private static boolean isCurrentUser(
            String uid
    ) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && uid.equals(user.getUid());
    }

    // =====================================
    // CURRENT WEEK IDENTIFIER
    // =====================================

    public static String getCurrentWeekId() {

        return getWeekId(
                Calendar.getInstance()
        );
    }

    public static String getWeekId(
            Calendar date
    ) {

        Calendar monday =
                (Calendar) date.clone();

        int daysSinceMonday =
                (monday.get(Calendar.DAY_OF_WEEK)
                        + 5) % 7;

        monday.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        monday.set(Calendar.HOUR_OF_DAY, 0);
        monday.set(Calendar.MINUTE, 0);
        monday.set(Calendar.SECOND, 0);
        monday.set(Calendar.MILLISECOND, 0);

        SimpleDateFormat formatter =
                new SimpleDateFormat(
                        "yyyy-MM-dd",
                        Locale.US
                );

        formatter.setTimeZone(
                monday.getTimeZone()
        );

        return formatter.format(
                monday.getTime()
        );
    }

    // =====================================
    // SYNCHRONIZE WEEKLY LEADERBOARD
    // =====================================

    public static synchronized void syncLeaderboard(
            Context context
    ) {

        Context app =
                context.getApplicationContext();

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null
                || !user.isEmailVerified()) {

            return;
        }

        final String uid = user.getUid();

        if (!OnboardingPreferences.isCompleted(app)) {

            return;
        }

        // =====================================
        // RETRIEVE LOCAL PUBLIC PROFILE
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

        if (!UsernameValidator.isValid(username)
                || username.length() > 30) {

            Log.w(TAG, "Invalid username");

            return;
        }

        final String avatarId =
                AvatarPreferences.getSelectedAvatarId(
                        app
                );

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
        // RETRIEVE WEEKLY TROPHY POINTS
        // =====================================

        Calendar today =
                Calendar.getInstance();

        final String weekId =
                getWeekId(today);

        final int weeklyPoints =
                TrophyManager.getWeeklyTrophyPoints(
                        app,
                        today
                );

        if (weeklyPoints < 0
                || weeklyPoints > 28) {

            Log.w(
                    TAG,
                    "Invalid weekly trophy points"
            );

            return;
        }

        // =====================================
        // ACCOUNT-SPECIFIC SYNC PREFERENCES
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
                                KEY_USERNAME,
                                ""
                        )
                );

        boolean avatarChanged =
                !avatarId.equals(
                        syncPreferences.getString(
                                KEY_AVATAR,
                                ""
                        )
                );

        boolean levelChanged =
                level != syncPreferences.getLong(
                        KEY_LEVEL,
                        -1L
                );

        boolean weekChanged =
                !weekId.equals(
                        syncPreferences.getString(
                                KEY_WEEK,
                                ""
                        )
                );

        boolean pointsChanged =
                weeklyPoints != syncPreferences.getInt(
                        KEY_POINTS,
                        -1
                );

        if (!usernameChanged
                && !avatarChanged
                && !levelChanged
                && !weekChanged
                && !pointsChanged) {

            Log.d(
                    TAG,
                    "Leaderboard already synchronized"
            );

            return;
        }

        // =====================================
        // OFFLINE HANDLING
        // =====================================

        if (!NetworkUtils.hasInternet(app)) {

            Log.d(
                    TAG,
                    "Leaderboard changes pending"
            );

            return;
        }

        // =====================================
        // PREVENT SIMULTANEOUS UPLOADS
        // =====================================

        if (activeUploads.contains(uid)) {
            return;
        }

        if (!isCurrentUser(uid)) {
            return;
        }

        activeUploads.add(uid);

        // =====================================
        // BUILD REUSABLE LEADERBOARD DOCUMENT
        // =====================================

        Map<String, Object> entry =
                new HashMap<>();

        entry.put(
                "username",
                username
        );

        entry.put(
                "avatarId",
                avatarId
        );

        entry.put(
                "level",
                level
        );

        entry.put(
                "weekId",
                weekId
        );

        entry.put(
                "weeklyTrophyPoints",
                weeklyPoints
        );

        entry.put(
                "updatedAt",
                FieldValue.serverTimestamp()
        );

        // =====================================
        // UPLOAD TO FIRESTORE
        // =====================================

        FirebaseFirestore.getInstance()

                .collection(COLLECTION)

                .document(uid)

                .set(entry)

                .addOnCompleteListener(task -> {

                    synchronized (
                            FirebaseLeaderboardManager.class
                    ) {

                        activeUploads.remove(uid);

                        if (task.isSuccessful()) {

                            syncPreferences.edit()

                                    .putString(
                                            KEY_USERNAME,
                                            username
                                    )

                                    .putString(
                                            KEY_AVATAR,
                                            avatarId
                                    )

                                    .putLong(
                                            KEY_LEVEL,
                                            level
                                    )

                                    .putString(
                                            KEY_WEEK,
                                            weekId
                                    )

                                    .putInt(
                                            KEY_POINTS,
                                            weeklyPoints
                                    )

                                    .apply();

                            Log.d(
                                    TAG,
                                    "Leaderboard synchronization successful"
                            );

                            // Check whether new changes
                            // occurred during the upload.

                            if (isCurrentUser(uid)) {

                                syncLeaderboard(app);
                            }

                        } else {

                            Log.e(
                                    TAG,
                                    "Leaderboard synchronization failed",
                                    task.getException()
                            );
                        }
                    }
                });
    }
}