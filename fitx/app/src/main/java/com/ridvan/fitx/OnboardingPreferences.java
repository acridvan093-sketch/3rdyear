package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class OnboardingPreferences {

    private static final String PREF_NAME =
            "fitx_onboarding";

    private static final String KEY_COMPLETED =
            "onboarding_completed";

    private OnboardingPreferences() {
    }

    // ACCOUNT-SPECIFIC STORAGE

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREF_NAME
        );
    }

    // CHECK ONBOARDING STATUS

    public static boolean isCompleted(
            Context context) {

        return prefs(context).getBoolean(
                KEY_COMPLETED,
                false
        );
    }

    // SAVE ONBOARDING COMPLETION

    public static boolean markCompleted(
            Context context) {

        return prefs(context)
                .edit()
                .putBoolean(KEY_COMPLETED, true)
                .commit();
    }
}