package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class FreestyleRecords {

    private static final String PREFS_NAME =
            "fitx_freestyle_records";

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

    private static SharedPreferences prefs(
            Context context) {

        return context.getSharedPreferences(

                PREFS_NAME,

                Context.MODE_PRIVATE
        );
    }

    // =====================================
    // ASSIGNED PUSH-UP VARIATION
    // =====================================

    public static String getAssignedPushupId(
            Context context) {

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(context);

        if (plan.pushUp.variation ==
                WorkoutPlanManager.Variation.KNEE_PUSHUPS) {

            return KNEE_PUSHUPS;
        }

        return PUSHUPS;
    }

    public static boolean usesKneePushups(
            Context context) {

        return KNEE_PUSHUPS.equals(
                getAssignedPushupId(context)
        );
    }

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

    public static String getAssignedPushupName(
            Context context) {

        return getExerciseName(
                getAssignedPushupId(context)
        );
    }

    // =====================================
    // PERSONAL BEST
    // =====================================

    public static int getBest(
            Context context,
            String exerciseId) {

        if (!isValidExercise(exerciseId)) {

            return 0;
        }

        return prefs(context).getInt(

                exerciseId,

                0
        );
    }

    // =====================================
    // SAVE NEW PERSONAL BEST
    // =====================================

    public static synchronized boolean saveIfBest(
            Context context,
            String exerciseId,
            int result) {

        if (!isValidExercise(exerciseId) ||

                result < 0) {

            return false;
        }

        int currentBest =
                getBest(
                        context,
                        exerciseId
                );

        if (result <= currentBest) {

            return false;
        }

        return prefs(context).edit()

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

        return PUSHUPS.equals(exerciseId) ||

                KNEE_PUSHUPS.equals(exerciseId) ||

                SQUATS.equals(exerciseId) ||

                PLANK.equals(exerciseId);
    }
}