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

    // =====================================
    // SYNCHRONIZATION STORAGE KEYS
    // =====================================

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

    // =====================================
    // ACTIVE UPLOAD TRACKING
    // =====================================

    private static final Set<String> activeUploads =
            new HashSet<>();

    private FirebaseLeaderboardManager() {
    }

    // =====================================
    // ACCOUNT VALIDATION
    // =====================================

    private static boolean isCurrentUser(
            String uid) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        return uid != null

                && user != null

                && user.isEmailVerified()

                && uid.equals(user.getUid());
    }

    private static boolean isActiveAccount(
            Context context,
            String uid) {

        return isCurrentUser(uid)

                && AccountDeletionState.isAccountActive(

                context,

                uid
        );
    }

    // =====================================
    // LEADERBOARD SECURITY VALIDATION
    // =====================================

    private static boolean canSynchronize(
            Context context,
            String uid) {

        if (!isActiveAccount(
                context,
                uid
        )) {

            return false;
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        context
                );

        if (status !=
                TimeSecurityManager.Status.VALID) {

            Log.w(

                    TAG,

                    "Leaderboard synchronization paused: "

                            + status.name()
            );

            return false;
        }

        return isActiveAccount(
                context,
                uid
        );
    }

    // =====================================
    // CURRENT WEEK IDENTIFIER
    // =====================================

    public static String getCurrentWeekId() {

        return getWeekId(
                Calendar.getInstance()
        );
    }

    // =====================================
    // CALCULATE MONDAY-BASED WEEK ID
    // =====================================

    public static String getWeekId(
            Calendar date) {

        Calendar monday =
                (Calendar) date.clone();

        int daysSinceMonday =

                (monday.get(Calendar.DAY_OF_WEEK)
                        + 5) % 7;

        monday.add(

                Calendar.DAY_OF_YEAR,

                -daysSinceMonday
        );

        monday.set(
                Calendar.HOUR_OF_DAY,
                0
        );

        monday.set(
                Calendar.MINUTE,
                0
        );

        monday.set(
                Calendar.SECOND,
                0
        );

        monday.set(
                Calendar.MILLISECOND,
                0
        );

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
            Context context) {

        Context app =
                context.getApplicationContext();

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null

                || !user.isEmailVerified()) {

            return;
        }

        final String uid =
                user.getUid();

        // =====================================
        // PREVENT SYNC DURING ACCOUNT DELETION
        // =====================================

        if (!isActiveAccount(
                app,
                uid
        )) {

            Log.d(

                    TAG,

                    "Leaderboard synchronization blocked"
            );

            return;
        }

        if (!OnboardingPreferences.isCompleted(
                app
        )) {

            return;
        }

        // =====================================
        // VALIDATE PERSISTENT DEVICE TIME
        // =====================================

        if (!canSynchronize(
                app,
                uid
        )) {

            return;
        }

        // =====================================
        // PREVENT SIMULTANEOUS UPLOADS
        // =====================================

        if (activeUploads.contains(uid)) {

            return;
        }

        try {

            prepareLeaderboardUpload(
                    app,
                    uid
            );

        } catch (RuntimeException exception) {

            Log.e(

                    TAG,

                    "Unable to prepare leaderboard synchronization",

                    exception
            );
        }
    }

    // =====================================
    // PREPARE LEADERBOARD DATA
    // =====================================

    private static void prepareLeaderboardUpload(
            Context app,
            String uid) {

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

            Log.w(

                    TAG,

                    "Invalid username"
            );

            return;
        }

        // =====================================
        // RETRIEVE PUBLIC AVATAR
        // =====================================

        if (!isActiveAccount(
                app,
                uid
        )) {

            return;
        }

        final String avatarId =
                AvatarPreferences.getSelectedAvatarId(
                        app
                );

        if (avatarId == null

                || avatarId.isEmpty()

                || avatarId.length() > 50) {

            Log.w(

                    TAG,

                    "Invalid avatar"
            );

            return;
        }

        // =====================================
        // RETRIEVE CURRENT LEVEL
        // =====================================

        final long level =
                Math.max(

                        1L,

                        LevelManager.calculate(

                                DailyQuestProgress
                                        .getTotalXp(app)

                        ).level
                );

        // =====================================
        // VALIDATE TIME BEFORE WEEK CALCULATION
        // =====================================

        if (!canSynchronize(
                app,
                uid
        )) {

            return;
        }

        // Capture a consistent calendar reference
        // for the week identifier and trophy total.

        Calendar today =
                Calendar.getInstance();

        final String weekId =
                getWeekId(today);

        final int weeklyPoints =
                TrophyManager.getWeeklyTrophyPoints(

                        app,

                        today
                );

        // =====================================
        // VALIDATE WEEKLY TROPHY LIMIT
        // =====================================

        if (weeklyPoints < 0

                || weeklyPoints >
                TrophyManager.MAX_WEEKLY_POINTS) {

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

        String lastSyncedWeek =
                syncPreferences.getString(

                        KEY_WEEK,

                        ""
                );

        int lastSyncedPoints =
                syncPreferences.getInt(

                        KEY_POINTS,

                        -1
                );

        long lastSyncedLevel =
                syncPreferences.getLong(

                        KEY_LEVEL,

                        -1L
                );

        // =====================================
        // PREVENT BACKWARD WEEK SYNCHRONIZATION
        // =====================================

        if (lastSyncedWeek != null

                && !lastSyncedWeek.isEmpty()

                && weekId.compareTo(
                lastSyncedWeek
        ) < 0) {

            Log.w(

                    TAG,

                    "Leaderboard synchronization blocked: "

                            + "week moved backward"
            );

            return;
        }

        // =====================================
        // SAME-WEEK TROPHY PROTECTION
        // =====================================

        boolean sameWeek =

                weekId.equals(
                        lastSyncedWeek
                );

        if (sameWeek

                && lastSyncedPoints >= 0

                && weeklyPoints < lastSyncedPoints) {

            Log.w(

                    TAG,

                    "Leaderboard synchronization blocked: "

                            + "weekly points decreased"
            );

            return;
        }

        // =====================================
        // LIFETIME LEVEL PROTECTION
        // =====================================

        if (lastSyncedLevel >= 1L

                && level < lastSyncedLevel) {

            Log.w(

                    TAG,

                    "Leaderboard synchronization blocked: "

                            + "lifetime level decreased"
            );

            return;
        }

        // =====================================
        // DETECT PUBLIC PROFILE CHANGES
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

                level != lastSyncedLevel;

        boolean weekChanged =

                !weekId.equals(
                        lastSyncedWeek
                );

        boolean pointsChanged =

                weeklyPoints != lastSyncedPoints;

        // Avoid unnecessary Firestore writes
        // when nothing has changed.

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

        if (!NetworkUtils.hasInternet(
                app
        )) {

            Log.d(

                    TAG,

                    "Leaderboard changes pending"
            );

            // Do not mark the data synchronized.
            //
            // Local progress remains available
            // and will be uploaded when the
            // existing sync manager retries.

            return;
        }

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
        // FINAL SECURITY VALIDATION
        // =====================================

        if (!canSynchronize(
                app,
                uid
        )) {

            return;
        }

        // If the date changed while preparing
        // the upload, avoid using a stale snapshot.

        Calendar currentDate =
                Calendar.getInstance();

        if (!weekId.equals(
                getWeekId(currentDate)
        )) {

            Log.d(

                    TAG,

                    "Week changed during synchronization"
            );

            return;
        }

        if (!QuestCycleManager.getDateKey(today)

                .equals(

                        QuestCycleManager.getDateKey(
                                currentDate
                        )
                )) {

            Log.d(

                    TAG,

                    "Date changed during synchronization"
            );

            return;
        }

        if (activeUploads.contains(uid)) {

            return;
        }

        if (!isActiveAccount(
                app,
                uid
        )) {

            return;
        }

        // =====================================
        // UPLOAD TO FIRESTORE
        // =====================================

        activeUploads.add(uid);

        try {

            FirebaseFirestore.getInstance()

                    .collection(COLLECTION)

                    .document(uid)

                    .set(entry)

                    .addOnCompleteListener(task -> {

                        boolean synchronizeAgain = false;

                        synchronized (
                                FirebaseLeaderboardManager.class
                        ) {

                            activeUploads.remove(uid);

                            // Ignore callbacks belonging
                            // to an inactive account.

                            if (!isActiveAccount(

                                    app,

                                    uid
                            )) {

                                return;
                            }

                            if (task.isSuccessful()) {

                                // Record the exact snapshot
                                // acknowledged by Firestore.
                                //
                                // Never substitute a newly
                                // calculated week or score.

                                boolean saved =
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

                                                .commit();

                                if (!saved) {

                                    Log.w(

                                            TAG,

                                            "Unable to save synchronization state"
                                    );

                                    return;
                                }

                                Log.d(

                                        TAG,

                                        "Leaderboard synchronization successful"
                                );

                                // Check whether additional
                                // changes occurred while the
                                // upload was in progress.

                                synchronizeAgain = true;

                            } else {

                                // Leave local synchronization
                                // preferences unchanged.
                                //
                                // Existing retry mechanisms
                                // can attempt another upload.

                                Log.e(

                                        TAG,

                                        "Leaderboard synchronization failed",

                                        task.getException()
                                );
                            }
                        }

                        // Perform the next validation outside
                        // the callback's synchronized block.

                        if (synchronizeAgain

                                && isActiveAccount(

                                app,

                                uid
                        )) {

                            syncLeaderboard(app);
                        }
                    });

        } catch (RuntimeException exception) {

            // Prevent a synchronous Firebase
            // failure from permanently blocking
            // subsequent upload attempts.

            activeUploads.remove(uid);

            Log.e(

                    TAG,

                    "Unable to start leaderboard upload",

                    exception
            );
        }
    }

    // =====================================
    // CHECK ACTIVE LEADERBOARD UPLOAD
    // =====================================

    public static synchronized boolean isUploadInProgress(
            String uid) {

        return uid != null

                && activeUploads.contains(uid);
    }

    // =====================================
    // ACCOUNT DELETION STORAGE BARRIER
    // =====================================

    public static synchronized void awaitStorageIdle() {

        // Acquiring this synchronized method
        // waits for synchronous preparation and
        // local callback storage operations.
        //
        // It does not wait for an outstanding
        // Firestore network request.
        //
        // FirebaseSyncManager must separately
        // handle pending Firestore writes during
        // account deletion.
    }
}