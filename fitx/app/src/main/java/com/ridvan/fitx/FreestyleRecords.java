
package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class FreestyleRecords {

    private static final String PREFS_NAME =
            "fitx_freestyle_records";

    public static final String PUSHUPS =
            "pushups";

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
    // GET PERSONAL BEST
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
    // SAVE ONLY IF NEW RECORD IS HIGHER
    // =====================================

    public static boolean saveIfBest(
            Context context,
            String exerciseId,
            int result) {

        if (!isValidExercise(exerciseId) ||
                result < 0) {

            return false;
        }

        int currentBest =
                getBest(context, exerciseId);

        if (result <= currentBest) {
            return false;
        }

        prefs(context).edit()
                .putInt(
                        exerciseId,
                        result
                )
                .apply();

        return true;
    }

    private static boolean isValidExercise(
            String exerciseId) {

        return PUSHUPS.equals(exerciseId) ||
                SQUATS.equals(exerciseId) ||
                PLANK.equals(exerciseId);
    }
}
