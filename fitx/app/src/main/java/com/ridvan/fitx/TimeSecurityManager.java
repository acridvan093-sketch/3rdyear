package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

public final class TimeSecurityManager {

    // =====================================
    // STORAGE KEYS
    // =====================================

    private static final String PREFS_NAME =
            "fitx_time_security";

    private static final String KEY_ANCHOR_WALL_TIME =
            "anchor_wall_time";

    private static final String KEY_ANCHOR_ELAPSED_TIME =
            "anchor_elapsed_time";

    private static final String KEY_BOOT_COUNT =
            "anchor_boot_count";

    private static final String KEY_LAST_VALID_TIME =
            "last_valid_time";

    private static final String KEY_SECURITY_STATUS =
            "security_status";

    private static final String KEY_CLOCK_DIFFERENCE =
            "clock_difference";

    private static final String KEY_LAST_RECOVERY_TIME =
            "last_recovery_time";

    // =====================================
    // SECURITY CONFIGURATION
    // =====================================

    public static final long MAX_CLOCK_DIFFERENCE =
            2 * 60 * 1000L;

    private static final long CHECKPOINT_INTERVAL =
            60 * 1000L;

    // =====================================
    // VALIDATION STATUS
    // =====================================

    public enum Status {

        VALID,

        CLOCK_MOVED_FORWARD,

        CLOCK_MOVED_BACKWARD,

        REBOOT_VERIFICATION_REQUIRED,

        ACCOUNT_UNAVAILABLE,

        STORAGE_ERROR
    }

    private TimeSecurityManager() {
    }

    // =====================================
    // ACCOUNT-SPECIFIC PREFERENCES
    // =====================================

    private static SharedPreferences prefs(
            Context context,
            String uid) {

        return UserStorage.getPreferencesForUser(
                context,
                PREFS_NAME,
                uid
        );
    }

    // =====================================
    // DEVICE BOOT COUNTER
    // =====================================

    private static int getBootCount(
            Context context) {

        try {

            return Settings.Global.getInt(

                    context.getContentResolver(),

                    Settings.Global.BOOT_COUNT,

                    -1
            );

        } catch (RuntimeException exception) {

            return -1;
        }
    }

    // =====================================
    // LATEST EXISTING REWARD TIME
    // =====================================

    private static long getLatestRewardTime(
            Context context,
            String uid) {

        SharedPreferences questPreferences =
                UserStorage.getPreferencesForUser(

                        context,

                        "fitx_daily_quest",

                        uid
                );

        SharedPreferences trophyPreferences =
                UserStorage.getPreferencesForUser(

                        context,

                        "fitx_trophies",

                        uid
                );

        long questTime =
                questPreferences.getLong(
                        "completion_time",
                        0L
                );

        long freestyleTime =
                trophyPreferences.getLong(
                        "last_freestyle_reward_time",
                        0L
                );

        return Math.max(
                questTime,
                freestyleTime
        );
    }

    // =====================================
    // MAIN TIME VALIDATION
    // =====================================

    public static synchronized Status validateTime(
            Context context) {

        Context app =
                context.getApplicationContext();

        if (!UserStorage.hasAuthenticatedUser()) {

            return Status.ACCOUNT_UNAVAILABLE;
        }

        String uid =
                UserStorage.getCurrentUserId();

        if (!AccountDeletionState.isAccountActive(
                app,
                uid
        )) {

            return Status.ACCOUNT_UNAVAILABLE;
        }

        SharedPreferences preferences =
                prefs(app, uid);

        long wallTime =
                System.currentTimeMillis();

        long elapsedTime =
                SystemClock.elapsedRealtime();

        int bootCount =
                getBootCount(app);

        long latestRewardTime =
                getLatestRewardTime(
                        app,
                        uid
                );

        // =====================================
        // PREVENT TIME BEFORE EXISTING REWARDS
        // =====================================

        if (wallTime < latestRewardTime) {

            return saveInvalidStatus(

                    preferences,

                    Status.CLOCK_MOVED_BACKWARD,

                    wallTime - latestRewardTime
            );
        }

        // =====================================
        // FIRST-TIME INITIALIZATION
        // =====================================

        if (!preferences.contains(
                KEY_ANCHOR_WALL_TIME
        )) {

            return saveAnchor(

                    app,

                    uid,

                    preferences,

                    wallTime,

                    elapsedTime,

                    bootCount,

                    false
            );
        }

        // =====================================
        // READ STORED TIME REFERENCES
        // =====================================

        long anchorWallTime =
                preferences.getLong(
                        KEY_ANCHOR_WALL_TIME,
                        0L
                );

        long anchorElapsedTime =
                preferences.getLong(
                        KEY_ANCHOR_ELAPSED_TIME,
                        0L
                );

        long lastValidTime =
                preferences.getLong(

                        KEY_LAST_VALID_TIME,

                        anchorWallTime
                );

        int previousBootCount =
                preferences.getInt(
                        KEY_BOOT_COUNT,
                        -1
                );

        if (anchorWallTime <= 0L

                || anchorElapsedTime < 0L) {

            return Status.STORAGE_ERROR;
        }

        // =====================================
        // IDENTIFY DEVICE REBOOT
        // =====================================

        boolean bootCountAvailable =

                bootCount >= 0

                        && previousBootCount >= 0;

        boolean rebootDetected =

                elapsedTime < anchorElapsedTime

                        || (bootCountAvailable

                        && bootCount != previousBootCount);

        // =====================================
        // OFFLINE REBOOT RECOVERY
        // =====================================

        if (rebootDetected) {

            return recoverAfterReboot(

                    app,

                    uid,

                    preferences,

                    wallTime,

                    elapsedTime,

                    bootCount,

                    Math.max(
                            lastValidTime,
                            latestRewardTime
                    )
            );
        }

        // =====================================
        // SAME-BOOT TIME COMPARISON
        // =====================================

        long elapsedDifference =

                elapsedTime

                        - anchorElapsedTime;

        long expectedWallTime =

                anchorWallTime

                        + elapsedDifference;

        long clockDifference =

                wallTime

                        - expectedWallTime;

        // =====================================
        // DETECT FORWARD MANIPULATION
        // =====================================

        if (clockDifference >
                MAX_CLOCK_DIFFERENCE) {

            return saveInvalidStatus(

                    preferences,

                    Status.CLOCK_MOVED_FORWARD,

                    clockDifference
            );
        }

        // =====================================
        // DETECT BACKWARD MANIPULATION
        // =====================================

        if (clockDifference <
                -MAX_CLOCK_DIFFERENCE) {

            return saveInvalidStatus(

                    preferences,

                    Status.CLOCK_MOVED_BACKWARD,

                    clockDifference
            );
        }

        // =====================================
        // CHECK LAST VALID TIME
        // =====================================

        if (wallTime <
                lastValidTime - MAX_CLOCK_DIFFERENCE) {

            return saveInvalidStatus(

                    preferences,

                    Status.CLOCK_MOVED_BACKWARD,

                    wallTime - lastValidTime
            );
        }

        // =====================================
        // ACCEPT VALID TIME
        // =====================================

        return saveValidCheckpoint(

                app,

                uid,

                preferences,

                wallTime,

                lastValidTime
        );
    }

    // =====================================
    // RECOVER AFTER NORMAL PHONE RESTART
    // =====================================

    private static Status recoverAfterReboot(
            Context context,
            String uid,
            SharedPreferences preferences,
            long wallTime,
            long elapsedTime,
            int bootCount,
            long lastTrustedTime) {

        // Reject a clock earlier than
        // the last accepted device time.

        if (wallTime < lastTrustedTime) {

            return saveInvalidStatus(

                    preferences,

                    Status.CLOCK_MOVED_BACKWARD,

                    wallTime - lastTrustedTime
            );
        }

        // Estimate the device's latest boot time.
        // elapsedRealtime includes deep sleep.

        long estimatedBootTime =

                wallTime

                        - elapsedTime;

        // A new boot cannot legitimately have
        // started significantly before our
        // previous validated time reference.

        if (estimatedBootTime <

                lastTrustedTime

                        - MAX_CLOCK_DIFFERENCE) {

            return saveInvalidStatus(

                    preferences,

                    Status.CLOCK_MOVED_BACKWARD,

                    estimatedBootTime
                            - lastTrustedTime
            );
        }

        // Offline recovery policy:
        //
        // The device's powered-off duration
        // cannot be independently verified.
        //
        // Accept a plausible new time reference
        // rather than permanently locking
        // legitimate offline users.

        return saveAnchor(

                context,

                uid,

                preferences,

                wallTime,

                elapsedTime,

                bootCount,

                true
        );
    }

    // =====================================
    // SAVE INITIAL OR RECOVERED ANCHOR
    // =====================================

    private static Status saveAnchor(
            Context context,
            String uid,
            SharedPreferences preferences,
            long wallTime,
            long elapsedTime,
            int bootCount,
            boolean rebootRecovery) {

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return Status.ACCOUNT_UNAVAILABLE;
        }

        SharedPreferences.Editor editor =
                preferences.edit()

                        .putLong(

                                KEY_ANCHOR_WALL_TIME,

                                wallTime
                        )

                        .putLong(

                                KEY_ANCHOR_ELAPSED_TIME,

                                elapsedTime
                        )

                        .putInt(

                                KEY_BOOT_COUNT,

                                bootCount
                        )

                        .putLong(

                                KEY_LAST_VALID_TIME,

                                wallTime
                        )

                        .putString(

                                KEY_SECURITY_STATUS,

                                Status.VALID.name()
                        )

                        .putLong(

                                KEY_CLOCK_DIFFERENCE,

                                0L
                        );

        if (rebootRecovery) {

            editor.putLong(

                    KEY_LAST_RECOVERY_TIME,

                    wallTime
            );
        }

        return editor.commit()

                ? Status.VALID

                : Status.STORAGE_ERROR;
    }

    // =====================================
    // SAVE VALID CHECKPOINT
    // =====================================

    private static Status saveValidCheckpoint(
            Context context,
            String uid,
            SharedPreferences preferences,
            long wallTime,
            long lastValidTime) {

        Status previousStatus =
                readStatus(preferences);

        boolean needsUpdate =

                previousStatus != Status.VALID

                        || wallTime - lastValidTime

                        >= CHECKPOINT_INTERVAL;

        if (!needsUpdate) {

            return Status.VALID;
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return Status.ACCOUNT_UNAVAILABLE;
        }

        // Keep the original clock anchor.
        //
        // Updating the anchor on every check
        // would allow repeated small clock
        // adjustments to accumulate unnoticed.

        boolean saved = preferences.edit()

                .putLong(

                        KEY_LAST_VALID_TIME,

                        Math.max(
                                lastValidTime,
                                wallTime
                        )
                )

                .putString(

                        KEY_SECURITY_STATUS,

                        Status.VALID.name()
                )

                .putLong(

                        KEY_CLOCK_DIFFERENCE,

                        0L
                )

                .commit();

        return saved

                ? Status.VALID

                : Status.STORAGE_ERROR;
    }

    // =====================================
    // RECORD INVALID TIME
    // =====================================

    private static Status saveInvalidStatus(
            SharedPreferences preferences,
            Status status,
            long clockDifference) {

        Status previousStatus =
                readStatus(preferences);

        long previousDifference =
                preferences.getLong(

                        KEY_CLOCK_DIFFERENCE,

                        0L
                );

        // Avoid unnecessary preference writes
        // when the same condition is detected.

        if (previousStatus == status

                && Math.abs(

                previousDifference

                        - clockDifference

        ) < 1000L) {

            return status;
        }

        // Never replace the original anchor
        // using a suspicious device time.

        boolean saved = preferences.edit()

                .putString(

                        KEY_SECURITY_STATUS,

                        status.name()
                )

                .putLong(

                        KEY_CLOCK_DIFFERENCE,

                        clockDifference
                )

                .commit();

        return saved

                ? status

                : Status.STORAGE_ERROR;
    }

    // =====================================
    // READ SAVED SECURITY STATUS
    // =====================================

    private static Status readStatus(
            SharedPreferences preferences) {

        String savedStatus =
                preferences.getString(

                        KEY_SECURITY_STATUS,

                        Status.VALID.name()
                );

        try {

            return Status.valueOf(savedStatus);

        } catch (RuntimeException exception) {

            return Status.STORAGE_ERROR;
        }
    }

    // =====================================
    // PUBLIC REWARD VALIDATION
    // =====================================

    public static boolean canEarnRewards(
            Context context) {

        return validateTime(context)

                == Status.VALID;
    }

    // =====================================
    // GET LAST VALIDATED TIME
    // =====================================

    public static long getLastValidTime(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0L;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return prefs(context, uid).getLong(

                KEY_LAST_VALID_TIME,

                0L
        );
    }

    // =====================================
    // GET LAST REBOOT RECOVERY TIME
    // =====================================

    public static long getLastRecoveryTime(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0L;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return prefs(context, uid).getLong(

                KEY_LAST_RECOVERY_TIME,

                0L
        );
    }

    // =====================================
    // GET DETECTED CLOCK DIFFERENCE
    // =====================================

    public static long getClockDifferenceMillis(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0L;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return prefs(context, uid).getLong(

                KEY_CLOCK_DIFFERENCE,

                0L
        );
    }

    // =====================================
    // WAIT FOR SECURITY STORAGE OPERATIONS
    // =====================================

    public static synchronized void awaitStorageIdle() {

        // Acquiring this synchronized method
        // waits for an active synchronized
        // validation operation to finish.
        //
        // Used during account deletion.
    }

    // =====================================
    // USER-FRIENDLY STATUS MESSAGES
    // =====================================

    public static String getStatusMessage(
            Status status) {

        if (status == null) {

            return "Unable to validate device time.";
        }

        switch (status) {

            case CLOCK_MOVED_FORWARD:

                return "Your device clock has moved forward. "
                        + "Restore the correct date and time "
                        + "to unlock workout rewards.";

            case CLOCK_MOVED_BACKWARD:

                return "Your device clock has moved backward. "
                        + "Restore the correct date and time "
                        + "to unlock workout rewards.";

            case REBOOT_VERIFICATION_REQUIRED:

                return "Your device time requires verification.";

            case ACCOUNT_UNAVAILABLE:

                return "Your workout account is unavailable.";

            case STORAGE_ERROR:

                return "Unable to validate device time. "
                        + "Please try again.";

            case VALID:

            default:

                return "Device time check passed.";
        }
    }

    public static String getStatusMessage(
            Context context) {

        return getStatusMessage(

                validateTime(context)
        );
    }
}