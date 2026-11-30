package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class FitnessPreferences {

    private static final String PREF_NAME = "fitx_fitness";
    private static final String KEY_HEIGHT = "height_cm";
    private static final String KEY_WEIGHT = "weight_range";

    // Exercises

    public static final String SQUAT = "squat";
    public static final String PUSHUP = "pushup";
    public static final String PLANK = "plank";

    // Experience

    public static final String BEGINNER = "beginner";
    public static final String INTERMEDIATE = "intermediate";

    // Retained for compatibility with older saved data.

    public static final String PRO = "pro";

    // Ability answers

    public static final String YES = "yes";
    public static final String NO = "no";
    public static final String UNSURE = "unsure";
    public static final String NOT_ASKED = "not_asked";
    public static final String NOT_SET = "not_set";

    private static final String[] WEIGHT_RANGES = {

            "Select weight range",
            "Below 30 kg",
            "30–39 kg",
            "40–49 kg",
            "50–59 kg",
            "60–69 kg",
            "70–79 kg",
            "80–89 kg",
            "90–99 kg",
            "100–109 kg",
            "110–119 kg",
            "120 kg or above",
            "Prefer not to say"
    };

    private static final String[] WEIGHT_IDS = {

            "not_set",
            "below_30",
            "30_39",
            "40_49",
            "50_59",
            "60_69",
            "70_79",
            "80_89",
            "90_99",
            "100_109",
            "110_119",
            "120_plus",
            "undisclosed"
    };

    private FitnessPreferences() {
    }

    // =====================================
    // ACCOUNT-SPECIFIC STORAGE
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREF_NAME
        );
    }

    // =====================================
    // WEIGHT OPTIONS
    // =====================================

    public static String[] getWeightOptions() {

        return WEIGHT_RANGES.clone();
    }

    public static String getWeightId(int position) {

        if (position < 0
                || position >= WEIGHT_IDS.length) {

            return NOT_SET;
        }

        return WEIGHT_IDS[position];
    }

    public static int getWeightPosition(
            String weightId) {

        for (int i = 0; i < WEIGHT_IDS.length; i++) {

            if (WEIGHT_IDS[i].equals(weightId)) {

                return i;
            }
        }

        return 0;
    }

    // =====================================
    // SAVE COMPLETE ONBOARDING SURVEY
    // =====================================

    public static boolean saveFitnessSurvey(
            Context context,
            float heightCm,
            String weightId,
            String squatExperience,
            String pushupExperience,
            String plankExperience,
            String squatAbility,
            String pushupAbility,
            String plankAbility) {

        SharedPreferences.Editor editor =
                prefs(context)
                        .edit()
                        .putFloat(KEY_HEIGHT, heightCm)
                        .putString(KEY_WEIGHT, weightId);

        putAssessment(
                editor,
                SQUAT,
                squatExperience,
                squatAbility
        );

        putAssessment(
                editor,
                PUSHUP,
                pushupExperience,
                pushupAbility
        );

        putAssessment(
                editor,
                PLANK,
                plankExperience,
                plankAbility
        );

        return editor.commit();
    }

    // =====================================
    // UPDATE HEIGHT INDEPENDENTLY
    // =====================================

    public static boolean setHeightCm(
            Context context,
            float heightCm) {

        if (Float.isNaN(heightCm)
                || Float.isInfinite(heightCm)
                || (heightCm != 0f
                && (heightCm < 50f || heightCm > 250f))) {

            return false;
        }

        return prefs(context)
                .edit()
                .putFloat(KEY_HEIGHT, heightCm)
                .commit();
    }

    // =====================================
    // UPDATE WEIGHT INDEPENDENTLY
    // =====================================

    public static boolean setWeightRange(
            Context context,
            String weightId) {

        if (getWeightPosition(weightId) == 0) {

            return false;
        }

        return prefs(context)
                .edit()
                .putString(KEY_WEIGHT, weightId)
                .commit();
    }

    // =====================================
    // UPDATE EXERCISE ASSESSMENTS
    // =====================================

    public static boolean saveExerciseAssessments(
            Context context,
            String squatExperience,
            String pushupExperience,
            String plankExperience,
            String squatAbility,
            String pushupAbility,
            String plankAbility) {

        if (!isValidAssessment(
                squatExperience,
                squatAbility
        )
                || !isValidAssessment(
                pushupExperience,
                pushupAbility
        )
                || !isValidAssessment(
                plankExperience,
                plankAbility
        )) {

            return false;
        }

        SharedPreferences.Editor editor =
                prefs(context).edit();

        putAssessment(
                editor,
                SQUAT,
                squatExperience,
                squatAbility
        );

        putAssessment(
                editor,
                PUSHUP,
                pushupExperience,
                pushupAbility
        );

        putAssessment(
                editor,
                PLANK,
                plankExperience,
                plankAbility
        );

        return editor.commit();
    }

    // =====================================
    // VALIDATE EXERCISE ASSESSMENT
    // =====================================

    private static boolean isValidAssessment(
            String experience,
            String ability) {

        if (INTERMEDIATE.equals(experience)
                || PRO.equals(experience)) {

            return true;
        }

        return BEGINNER.equals(experience)
                && (YES.equals(ability)
                || NO.equals(ability)
                || UNSURE.equals(ability));
    }

    private static void putAssessment(
            SharedPreferences.Editor editor,
            String exercise,
            String experience,
            String ability) {

        // Convert old Pro selections to Intermediate.

        if (PRO.equals(experience)) {

            experience = INTERMEDIATE;
        }

        editor.putString(
                exercise + "_experience",
                experience
        );

        editor.putString(
                exercise + "_ability",
                BEGINNER.equals(experience)
                        ? ability
                        : NOT_ASKED
        );
    }

    // =====================================
    // RETRIEVE HEIGHT
    // =====================================

    public static float getHeightCm(
            Context context) {

        return prefs(context).getFloat(
                KEY_HEIGHT,
                0f
        );
    }

    public static boolean hasHeight(
            Context context) {

        return getHeightCm(context) > 0;
    }

    // =====================================
    // RETRIEVE WEIGHT
    // =====================================

    public static String getWeightRangeId(
            Context context) {

        return prefs(context).getString(
                KEY_WEIGHT,
                NOT_SET
        );
    }

    public static String getWeightRangeLabel(
            Context context) {

        int position = getWeightPosition(
                getWeightRangeId(context)
        );

        return position == 0
                ? "Not set"
                : WEIGHT_RANGES[position];
    }

    // =====================================
    // RETRIEVE EXPERIENCE
    // =====================================

    public static String getExperience(
            Context context,
            String exercise) {

        String value = prefs(context).getString(
                exercise + "_experience",
                NOT_SET
        );

        if (PRO.equals(value)) {

            return INTERMEDIATE;
        }

        return value;
    }

    public static String getExperienceLabel(
            Context context,
            String exercise) {

        String experience = getExperience(
                context,
                exercise
        );

        if (BEGINNER.equals(experience)) {

            return "Beginner";
        }

        if (INTERMEDIATE.equals(experience)) {

            return "Intermediate";
        }

        return "Not set";
    }

    // =====================================
    // RETRIEVE BEGINNER ABILITY
    // =====================================

    public static String getAbility(
            Context context,
            String exercise) {

        String experience = getExperience(
                context,
                exercise
        );

        if (INTERMEDIATE.equals(experience)) {

            return NOT_ASKED;
        }

        return prefs(context).getString(
                exercise + "_ability",
                NOT_SET
        );
    }
}