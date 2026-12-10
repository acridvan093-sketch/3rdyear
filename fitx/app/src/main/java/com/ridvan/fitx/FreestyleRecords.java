package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class FreestyleRecords {

    // =====================================
    // STORAGE CONFIGURATION
    // =====================================

    private static final String PREFS_NAME =
            "fitx_freestyle_records";

    // =====================================
    // SUPPORTED EXERCISES
    // =====================================

    public static final String PUSHUPS =
            "pushups";

    public static final String KNEE_PUSHUPS =
            "knee_pushups";

    public static final String SQUATS =
            "squats";

    public static final String PLANK =
            "plank";

    private FreestyleRecords() {
    }

    // =====================================
    // ACCOUNT-SPECIFIC STORAGE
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
    // ACCOUNT VALIDATION
    // =====================================

    private static boolean isActiveAccount(
            Context context,
            String uid) {

        return uid != null

                && !uid.isEmpty()

                && AccountDeletionState.isAccountActive(

                context,

                uid
        );
    }

    // =====================================
    // RECORD STORAGE SECURITY
    // =====================================

    private static boolean canSaveRecord(
            Context context,
            String uid) {

        if (!isActiveAccount(

                context,

                uid
        )) {

            return false;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        return isActiveAccount(

                context,

                uid
        );
    }

    // =====================================
    // ASSIGNED PUSH-UP VARIATION
    // =====================================

    public static String getAssignedPushupId(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            throw new IllegalStateException(
                    "No authenticated workout account"
            );
        }

        String uid =
                UserStorage.getCurrentUserId();

        if (!isActiveAccount(

                context,

                uid
        )) {

            throw new IllegalStateException(
                    "Workout account unavailable"
            );
        }

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(
                        context
                );

        if (!isActiveAccount(

                context,

                uid
        )) {

            throw new IllegalStateException(
                    "Workout account has changed"
            );
        }

        if (plan.pushUp.variation ==

                WorkoutPlanManager
                        .Variation.KNEE_PUSHUPS) {

            return KNEE_PUSHUPS;
        }

        return PUSHUPS;
    }

    // =====================================
    // CHECK ASSIGNED PUSH-UP MODE
    // =====================================

    public static boolean usesKneePushups(
            Context context) {

        return KNEE_PUSHUPS.equals(

                getAssignedPushupId(context)
        );
    }

    // =====================================
    // EXERCISE DISPLAY NAME
    // =====================================

    public static String getExerciseName(
            String exerciseId) {

        if (KNEE_PUSHUPS.equals(exerciseId)) {

            return "Knee Push-ups";
        }

        if (PUSHUPS.equals(exerciseId)) {

            return "Push-ups";
        }

        if (SQUATS.equals(exerciseId)) {

            return "Squats";
        }

        if (PLANK.equals(exerciseId)) {

            return "Plank";
        }

        return "Exercise";
    }

    // =====================================
    // ASSIGNED PUSH-UP DISPLAY NAME
    // =====================================

    public static String getAssignedPushupName(
            Context context) {

        return getExerciseName(

                getAssignedPushupId(context)
        );
    }

    // =====================================
    // READ CURRENT ACCOUNT PERSONAL BEST
    // =====================================

    public static int getBest(
            Context context,
            String exerciseId) {

        if (!isValidExercise(exerciseId)

                || !UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return getBest(

                context,

                exerciseId,

                uid
        );
    }

    // =====================================
    // READ PERSONAL BEST FOR SESSION OWNER
    // =====================================

    public static int getBest(
            Context context,
            String exerciseId,
            String uid) {

        if (!isValidExercise(exerciseId)

                || !isActiveAccount(

                context,

                uid
        )) {

            return 0;
        }

        int best =
                prefs(context, uid).getInt(

                        exerciseId,

                        0
                );

        if (!isActiveAccount(

                context,

                uid
        )) {

            return 0;
        }

        return Math.max(
                0,
                best
        );
    }

    // =====================================
    // SAVE CURRENT ACCOUNT PERSONAL BEST
    // =====================================

    public static boolean saveIfBest(
            Context context,
            String exerciseId,
            int result) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return saveIfBest(

                context,

                exerciseId,

                result,

                uid
        );
    }

    // =====================================
    // SECURE SESSION-SPECIFIC RECORD STORAGE
    // =====================================

    public static synchronized boolean saveIfBest(
            Context context,
            String exerciseId,
            int result,
            String uid) {

        // Reject unsupported exercises
        // and invalid workout results.

        if (!isValidExercise(exerciseId)

                || result <= 0) {

            return false;
        }

        // Verify the original session owner
        // and persistent device time.

        if (!canSaveRecord(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(

                        context,

                        uid
                );

        // Read the latest saved personal best
        // inside the synchronized operation.

        int currentBest =
                Math.max(

                        0,

                        preferences.getInt(

                                exerciseId,

                                0
                        )
                );

        // Equal or lower results cannot
        // replace an existing personal best.

        if (result <= currentBest) {

            return false;
        }

        // Revalidate immediately before
        // saving the new personal best.

        if (!canSaveRecord(

                context,

                uid
        )) {

            return false;
        }

        // Save synchronously so the caller
        // receives confirmation before
        // evaluating trophy eligibility.

        return preferences.edit()

                .putInt(

                        exerciseId,

                        result
                )

                .commit();
    }

    // =====================================
    // EXERCISE VALIDATION
    // =====================================

    private static boolean isValidExercise(
            String exerciseId) {

        return PUSHUPS.equals(exerciseId)

                || KNEE_PUSHUPS.equals(exerciseId)

                || SQUATS.equals(exerciseId)

                || PLANK.equals(exerciseId);
    }

    // =====================================
    // ACCOUNT DELETION STORAGE BARRIER
    // =====================================

    public static synchronized void awaitStorageIdle() {

        // Acquiring this synchronized method
        // waits for an ongoing personal-best
        // storage operation to finish.
        //
        // AccountDeletionManager uses this
        // barrier before removing local data.
    }
}