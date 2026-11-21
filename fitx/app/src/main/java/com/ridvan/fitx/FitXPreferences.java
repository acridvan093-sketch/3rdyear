
package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class FitXPreferences {

    private static final String PREF_NAME =
            "fitx_workout_preferences";

    private static final String KEY_REST_DURATION =
            "rest_duration_seconds";

    public static final int DEFAULT_REST_SECONDS = 20;

    public static final int MINIMUM_REST_SECONDS = 10;

    private FitXPreferences() {
        // Utility class.
    }

    // =====================================
    // REST DURATION
    // =====================================

    public static int getRestDurationSeconds(
            Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        int seconds = preferences.getInt(
                KEY_REST_DURATION,
                DEFAULT_REST_SECONDS
        );

        return isValidRestDuration(seconds)
                ? seconds
                : DEFAULT_REST_SECONDS;
    }

    public static void setRestDurationSeconds(
            Context context,
            int seconds) {

        if (!isValidRestDuration(seconds)) {

            throw new IllegalArgumentException(
                    "Unsupported rest duration"
            );
        }

        context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                )
                .edit()
                .putInt(KEY_REST_DURATION, seconds)
                .apply();
    }

    private static boolean isValidRestDuration(
            int seconds) {

        return seconds == 15
                || seconds == 20
                || seconds == 30
                || seconds == 45
                || seconds == 60;
    }

    // =====================================
    // MANDATORY REST
    // =====================================

    public static int getMinimumRestSeconds() {

        return MINIMUM_REST_SECONDS;
    }

    public static boolean canSkipRest(
            long elapsedSeconds) {

        return elapsedSeconds >= MINIMUM_REST_SECONDS;
    }
}
