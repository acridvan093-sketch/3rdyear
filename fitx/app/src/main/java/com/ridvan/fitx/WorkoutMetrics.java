
package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
public final class WorkoutMetrics {

    // =====================================
    // WORKOUT MODES
    // =====================================

    public static final String MODE_DAILY_QUEST =
            "daily_quest";

    public static final String MODE_FREESTYLE =
            "freestyle";

    // Temporary reference weight.
    // Personalized weight will be connected
    // during fitness onboarding.

    public static final double REFERENCE_WEIGHT_KG =
            60.0;

    // =====================================
    // STORAGE
    // =====================================

    private static final String PREFS_NAME =
            "fitx_workout_metrics";

    private static final Object STORAGE_LOCK =
            new Object();

    // =====================================
    // TIMING CONFIGURATION
    // =====================================

    private static final long MAX_FRAME_GAP_MS =
            1000L;

    private static final int SQUATS = 0;
    private static final int PUSHUPS = 1;
    private static final int PLANK = 2;

    // Approximate exercise-category MET values.
    // These represent reference intensities,
    // not individually measured energy expenditure.

    private static final double[] MET_VALUES = {
            3.0,
            3.8,
            2.8
    };

    // =====================================
    // SESSION STATE
    // =====================================

    private final long[] activeMillis =
            new long[3];

    private final long[] lastGoodFrameMs =
            new long[3];

    private final double sessionWeightKg;
    private final String sessionUserUid;

    private boolean saved = false;

    // =====================================
    // CONSTRUCTORS
    // =====================================

    public WorkoutMetrics() {

        this(REFERENCE_WEIGHT_KG);
    }

    // Ready for future personalized weight.

    public WorkoutMetrics(double weightKg) {

        // Capture the original workout owner's UID.

        sessionUserUid = UserStorage.getCurrentUserId();

        if (Double.isFinite(weightKg)
                && weightKg > 0.0) {

            sessionWeightKg = weightKg;

        } else {

            sessionWeightKg = REFERENCE_WEIGHT_KG;
        }

        Arrays.fill(
                lastGoodFrameMs,
                -1L
        );
    }
    // =====================================
    // EXERCISE INDEX
    // =====================================

    private int getIndex(String exerciseId) {

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            return SQUATS;
        }

        if (FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            return PUSHUPS;
        }

        if (FreestyleRecords.PLANK.equals(exerciseId)) {

            return PLANK;
        }

        return -1;
    }

    // =====================================
    // SQUAT AND PUSH-UP FRAME TIMING
    // =====================================

    public synchronized void recordFrame(
            String exerciseId,
            long now,
            boolean goodExerciseFrame) {

        int index = getIndex(exerciseId);

        if (index < 0
                || index == PLANK
                || saved
                || now < 0L) {

            return;
        }

        // Prevent overlapping exercise timers.

        for (int i = 0; i < lastGoodFrameMs.length; i++) {

            if (i != index) {

                lastGoodFrameMs[i] = -1L;
            }
        }

        // Invalid pose or interrupted exercise.

        if (!goodExerciseFrame) {

            lastGoodFrameMs[index] = -1L;

            return;
        }

        long previous =
                lastGoodFrameMs[index];

        // Reject out-of-order timestamps.

        if (previous >= 0L && now < previous) {

            return;
        }

        if (previous >= 0L) {

            long delta = now - previous;

            // Count only consecutive valid
            // exercise observations.

            if (delta > 0L
                    && delta <= MAX_FRAME_GAP_MS) {

                activeMillis[index] += delta;
            }
        }

        // A large gap establishes a new baseline
        // without counting the missing interval.

        lastGoodFrameMs[index] = now;
    }

    // =====================================
    // STOP INDIVIDUAL EXERCISE
    // =====================================

    public synchronized void stopExercise(
            String exerciseId) {

        int index =
                getIndex(exerciseId);

        if (index >= 0) {

            lastGoodFrameMs[index] = -1L;
        }
    }

    // =====================================
    // STOP ALL FRAME TIMERS
    // =====================================

    public synchronized void stopAllExercises() {

        Arrays.fill(
                lastGoodFrameMs,
                -1L
        );
    }

    // =====================================
    // PLANK VERIFIED HOLD TIME
    // =====================================

    public synchronized void recordPlankSeconds(
            int seconds) {

        if (saved || seconds < 0) {

            return;
        }

        // Stop other exercise frame timers.

        lastGoodFrameMs[SQUATS] = -1L;

        lastGoodFrameMs[PUSHUPS] = -1L;

        long verifiedMillis =
                seconds * 1000L;

        // PlankDetector provides the accumulated
        // verified hold duration.
        // Repeated readings must not be added twice.

        activeMillis[PLANK] = Math.max(
                activeMillis[PLANK],
                verifiedMillis
        );
    }

    // =====================================
    // INDIVIDUAL EXERCISE DURATION
    // =====================================

    public synchronized long getDurationMillis(
            String exerciseId) {

        int index =
                getIndex(exerciseId);

        return index >= 0
                ? activeMillis[index]
                : 0L;
    }

    // =====================================
    // TOTAL ACTIVE WORKOUT DURATION
    // =====================================

    public synchronized long getTotalDurationMillis() {

        return activeMillis[SQUATS]
                + activeMillis[PUSHUPS]
                + activeMillis[PLANK];
    }

    public synchronized double getTotalDurationMinutes() {

        return getTotalDurationMillis()
                / 60000.0;
    }

    // =====================================
    // FORMAT WORKOUT DURATION
    // =====================================

    public static String formatDuration(
            long millis) {

        long totalSeconds =
                Math.round(
                        Math.max(0L, millis)
                                / 1000.0
                );

        long hours =
                totalSeconds / 3600L;

        long minutes =
                (totalSeconds % 3600L) / 60L;

        long seconds =
                totalSeconds % 60L;

        if (hours > 0L) {

            return String.format(
                    Locale.US,
                    "%dh %02dm %02ds",
                    hours,
                    minutes,
                    seconds
            );
        }

        return String.format(
                Locale.US,
                "%dm %02ds",
                minutes,
                seconds
        );
    }

    // =====================================
    // REFERENCE WEIGHT
    // =====================================

    public double getSessionWeightKg() {

        return sessionWeightKg;
    }

    // =====================================
    // MET VALUE
    // =====================================

    public double getExerciseMet(
            String exerciseId) {

        int index =
                getIndex(exerciseId);

        return index >= 0
                ? MET_VALUES[index]
                : 0.0;
    }

    // =====================================
    // CENTRAL ACTIVE CALORIE FORMULA
    // =====================================

    public static double calculateActiveCalories(
            double met,
            double weightKg,
            double durationMinutes) {

        if (!Double.isFinite(met)
                || !Double.isFinite(weightKg)
                || !Double.isFinite(durationMinutes)
                || met <= 1.0
                || weightKg <= 0.0
                || durationMinutes <= 0.0) {

            return 0.0;
        }

        double calories =
                (met - 1.0)
                        * 3.5
                        * weightKg
                        * durationMinutes
                        / 200.0;

        if (!Double.isFinite(calories)) {

            return 0.0;
        }

        return Math.max(
                0.0,
                calories
        );
    }

    // =====================================
    // INDIVIDUAL EXERCISE CALORIES
    // =====================================

    public synchronized double getExerciseCalories(
            String exerciseId) {

        int index =
                getIndex(exerciseId);

        if (index < 0) {

            return 0.0;
        }

        double activeMinutes =
                activeMillis[index] / 60000.0;

        return calculateActiveCalories(
                MET_VALUES[index],
                sessionWeightKg,
                activeMinutes
        );
    }

    // =====================================
    // TOTAL WORKOUT CALORIES
    // =====================================

    public synchronized double getTotalCalories() {

        return getExerciseCalories(
                FreestyleRecords.SQUATS
        )

                + getExerciseCalories(
                FreestyleRecords.PUSHUPS
        )

                + getExerciseCalories(
                FreestyleRecords.PLANK
        );
    }

    // =====================================
    // FORMATTED CALORIE ESTIMATE
    // =====================================

    public synchronized String getFormattedCalories() {

        return String.format(
                Locale.US,
                "%.1f kcal",
                getTotalCalories()
        );
    }

    // =====================================
    // VALIDATE WORKOUT MODE
    // =====================================

    private static boolean isValidMode(
            String workoutMode) {

        return MODE_DAILY_QUEST.equals(workoutMode)
                || MODE_FREESTYLE.equals(workoutMode);
    }

    // =====================================
    // SHARED PREFERENCES
    // =====================================

    private static SharedPreferences getPreferences(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREFS_NAME
        );
    }

    // =====================================
    // SAVE COMPLETED WORKOUT SESSION
    // =====================================

    public synchronized void saveSession(
            Context context,
            String workoutMode) {
        // VERIFY ACCOUNT BEFORE SAVING WORKOUT DATA

        if (!AccountDeletionState.isAccountActive(
                context,
                sessionUserUid
        )) {

            stopAllExercises();

            return;
        }

        if (saved
                || !isValidMode(workoutMode)
                || getTotalDurationMillis() <= 0L) {

            return;
        }

        stopAllExercises();

        long sessionDuration =
                getTotalDurationMillis();

        double sessionCalories =
                getTotalCalories();

        String today =
                dateKey(new Date());

        String caloriesKey =
                workoutMode
                        + "_calories_"
                        + today;

        String durationKey =
                workoutMode
                        + "_duration_"
                        + today;

        String sessionCountKey =
                workoutMode
                        + "_sessions_"
                        + today;

        SharedPreferences prefs =
                UserStorage.getPreferencesForUser(
                        context,
                        PREFS_NAME,
                        sessionUserUid
                );

        // Serialize shared storage updates across
        // WorkoutMetrics instances in this process.

        synchronized (STORAGE_LOCK) {
            if (!AccountDeletionState.isAccountActive(
                    context,
                    sessionUserUid
            )) {

                return;
            }

            double previousCalories =
                    sanitizeCalories(
                            prefs.getFloat(
                                    caloriesKey,
                                    0f
                            )
                    );

            long previousDuration =
                    Math.max(
                            0L,
                            prefs.getLong(
                                    durationKey,
                                    0L
                            )
                    );

            long previousSessions =
                    Math.max(
                            0L,
                            prefs.getLong(
                                    sessionCountKey,
                                    0L
                            )
                    );

            prefs.edit()

                    .putFloat(
                            caloriesKey,
                            (float) (
                                    previousCalories
                                            + sessionCalories
                            )
                    )

                    .putLong(
                            durationKey,
                            previousDuration
                                    + sessionDuration
                    )

                    .putLong(
                            sessionCountKey,
                            previousSessions + 1L
                    )

                    .apply();

            saved = true;
        }
    }

    // =====================================
    // SESSION SAVE STATE
    // =====================================

    public synchronized boolean isSaved() {

        return saved;
    }

    // =====================================
    // READ INDIVIDUAL MODE CALORIES
    // =====================================

    public static double getModeCaloriesForDay(
            Context context,
            String workoutMode,
            String date) {

        if (!isValidMode(workoutMode)
                || date == null
                || date.isEmpty()) {

            return 0.0;
        }

        SharedPreferences prefs =
                getPreferences(context);

        return sanitizeCalories(
                prefs.getFloat(
                        workoutMode
                                + "_calories_"
                                + date,
                        0f
                )
        );
    }

    // =====================================
    // DAILY QUEST CALORIES
    // =====================================

    public static double getDailyQuestCaloriesForDay(
            Context context,
            String date) {

        return getModeCaloriesForDay(
                context,
                MODE_DAILY_QUEST,
                date
        );
    }

    public static double getTodayDailyQuestCalories(
            Context context) {

        return getDailyQuestCaloriesForDay(
                context,
                dateKey(new Date())
        );
    }

    // =====================================
    // FREESTYLE CALORIES
    // =====================================

    public static double getFreestyleCaloriesForDay(
            Context context,
            String date) {

        return getModeCaloriesForDay(
                context,
                MODE_FREESTYLE,
                date
        );
    }

    public static double getTodayFreestyleCalories(
            Context context) {

        return getFreestyleCaloriesForDay(
                context,
                dateKey(new Date())
        );
    }

    // =====================================
    // COMBINED CAMERA WORKOUT CALORIES
    // =====================================

    public static double getWorkoutCaloriesForDay(
            Context context,
            String date) {

        return getDailyQuestCaloriesForDay(
                context,
                date
        )

                + getFreestyleCaloriesForDay(
                context,
                date
        );
    }

    public static double getTodayWorkoutCalories(
            Context context) {

        return getWorkoutCaloriesForDay(
                context,
                dateKey(new Date())
        );
    }

    // =====================================
    // READ INDIVIDUAL MODE DURATION
    // =====================================

    public static long getModeDurationForDay(
            Context context,
            String workoutMode,
            String date) {

        if (!isValidMode(workoutMode)
                || date == null
                || date.isEmpty()) {

            return 0L;
        }

        SharedPreferences prefs =
                getPreferences(context);

        return Math.max(
                0L,
                prefs.getLong(
                        workoutMode
                                + "_duration_"
                                + date,
                        0L
                )
        );
    }

    // =====================================
    // DAILY QUEST DURATION HISTORY
    // =====================================

    public static long getDailyQuestDurationForDay(
            Context context,
            String date) {

        return getModeDurationForDay(
                context,
                MODE_DAILY_QUEST,
                date
        );
    }

    // =====================================
    // FREESTYLE DURATION HISTORY
    // =====================================

    public static long getFreestyleDurationForDay(
            Context context,
            String date) {

        return getModeDurationForDay(
                context,
                MODE_FREESTYLE,
                date
        );
    }

    // =====================================
    // COMBINED WORKOUT DURATION HISTORY
    // =====================================

    public static long getWorkoutDurationForDay(
            Context context,
            String date) {

        return getDailyQuestDurationForDay(
                context,
                date
        )

                + getFreestyleDurationForDay(
                context,
                date
        );
    }

    public static long getTodayWorkoutDuration(
            Context context) {

        return getWorkoutDurationForDay(
                context,
                dateKey(new Date())
        );
    }

    // =====================================
    // WORKOUT SESSION COUNT
    // =====================================

    public static long getModeSessionCountForDay(
            Context context,
            String workoutMode,
            String date) {

        if (!isValidMode(workoutMode)
                || date == null
                || date.isEmpty()) {

            return 0L;
        }

        SharedPreferences prefs =
                getPreferences(context);

        return Math.max(
                0L,
                prefs.getLong(
                        workoutMode
                                + "_sessions_"
                                + date,
                        0L
                )
        );
    }

    // =====================================
    // CHECK SAVED WORKOUT DATA
    // =====================================

    public static boolean hasWorkoutDataForDay(
            Context context,
            String date) {

        if (date == null || date.isEmpty()) {

            return false;
        }

        SharedPreferences prefs =
                getPreferences(context);

        return prefs.contains(
                MODE_DAILY_QUEST
                        + "_duration_"
                        + date
        )

                || prefs.contains(
                MODE_FREESTYLE
                        + "_duration_"
                        + date
        );
    }

    public static boolean hasTodayWorkoutData(
            Context context) {

        return hasWorkoutDataForDay(
                context,
                dateKey(new Date())
        );
    }

    // =====================================
    // SANITIZE STORED CALORIE VALUES
    // =====================================

    private static double sanitizeCalories(
            double calories) {

        if (!Double.isFinite(calories)
                || calories < 0.0) {

            return 0.0;
        }

        return calories;
    }

    // =====================================
    // DATE HELPER
    // =====================================

    private static String dateKey(Date date) {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(date);
    }
    // =====================================
// WAIT FOR ACTIVE WORKOUT STORAGE UPDATES
// =====================================

    static void awaitStorageIdle() {

        synchronized (STORAGE_LOCK) {
            // Wait for an existing storage operation
            // to leave the synchronized block.
        }
    }
}
