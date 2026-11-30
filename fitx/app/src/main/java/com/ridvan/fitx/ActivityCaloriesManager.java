
package com.ridvan.fitx;

import android.content.Context;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class ActivityCaloriesManager {

    // =====================================
    // TRACKING CONFIGURATION
    // =====================================

    private static final Object TRACKING_LOCK =
            new Object();

    // Identifies the current application process.

    private static final String PROCESS_ID =
            UUID.randomUUID().toString();

    // Conservative protection against delayed
    // step-counter readings after a workout.

    private static final long SENSOR_GUARD_NS =
            10_000_000_000L;

    private static final Set<Long> activeCameraSessions =
            new HashSet<>();

    private static long nextSessionId = 1L;

    private static long trackingGeneration = 0L;

    private static long walkingBlockedUntilNs = 0L;

    private ActivityCaloriesManager() {
    }

    // =====================================
    // START CAMERA WORKOUT SESSION
    // =====================================

    public static long beginCameraSession() {

        synchronized (TRACKING_LOCK) {

            long sessionId = nextSessionId++;

            activeCameraSessions.add(sessionId);

            trackingGeneration++;

            return sessionId;
        }
    }
    // =====================================
    // RESET TRACKING AFTER ACCOUNT CHANGE
    // =====================================

    public static void resetForAccountChange() {

        synchronized (TRACKING_LOCK) {

            // Remove previous camera sessions.

            activeCameraSessions.clear();

            // Invalidate earlier tracking boundaries.

            trackingGeneration++;

            // Protect against delayed sensor events.

            walkingBlockedUntilNs =
                    SystemClock.elapsedRealtimeNanos()
                            + SENSOR_GUARD_NS;
        }
    }

    // =====================================
    // END CAMERA WORKOUT SESSION
    // =====================================

    public static void endCameraSession(
            long sessionId) {

        synchronized (TRACKING_LOCK) {

            if (!activeCameraSessions.remove(
                    sessionId)) {

                return;
            }

            trackingGeneration++;

            // Allow time for delayed sensor events.

            if (activeCameraSessions.isEmpty()) {

                walkingBlockedUntilNs =
                        SystemClock.elapsedRealtimeNanos()
                                + SENSOR_GUARD_NS;
            }
        }
    }

    // =====================================
    // CHECK CAMERA WORKOUT STATUS
    // =====================================

    public static boolean isCameraWorkoutActive() {

        synchronized (TRACKING_LOCK) {

            return !activeCameraSessions.isEmpty();
        }
    }

    // =====================================
    // CHECK WALKING CALORIE TRACKING STATUS
    // =====================================

    public static boolean isWalkingTrackingAllowed() {

        synchronized (TRACKING_LOCK) {

            return activeCameraSessions.isEmpty()

                    && SystemClock.elapsedRealtimeNanos()
                    >= walkingBlockedUntilNs;
        }
    }

    // =====================================
    // STEP OBSERVATION BOUNDARY
    // =====================================

    public static final class StepBoundary {

        public final String processId;

        public final long generation;

        public final long sensorTimestampNs;

        public final boolean walkingEligible;

        private StepBoundary(
                String processId,
                long generation,
                long sensorTimestampNs,
                boolean walkingEligible) {

            this.processId = processId;

            this.generation = generation;

            this.sensorTimestampNs =
                    sensorTimestampNs;

            this.walkingEligible =
                    walkingEligible;
        }
    }

    // =====================================
    // CAPTURE STEP TRACKING BOUNDARY
    // =====================================

    public static StepBoundary captureStepBoundary(
            long sensorTimestampNs) {

        synchronized (TRACKING_LOCK) {

            long now =
                    SystemClock.elapsedRealtimeNanos();

            boolean validTimestamp =
                    sensorTimestampNs > 0L
                            && sensorTimestampNs <= now;

            boolean eligible =
                    validTimestamp

                            && activeCameraSessions.isEmpty()

                            && now >= walkingBlockedUntilNs

                            && sensorTimestampNs
                            >= walkingBlockedUntilNs;

            return new StepBoundary(
                    PROCESS_ID,
                    trackingGeneration,
                    sensorTimestampNs,
                    eligible
            );
        }
    }

    // =====================================
    // VALIDATE WALKING INTERVAL
    // =====================================

    public static boolean canCountWalkingInterval(
            String previousProcessId,
            long previousGeneration,
            boolean previousEligible,
            long previousTimestampNs,
            StepBoundary current) {

        if (current == null ||
                previousProcessId == null) {

            return false;
        }

        synchronized (TRACKING_LOCK) {

            // Reject unknown intervals across
            // application process restarts.

            if (!PROCESS_ID.equals(previousProcessId)
                    || !PROCESS_ID.equals(current.processId)) {

                return false;
            }

            // Both observations must belong
            // to an uninterrupted tracking period.

            if (previousGeneration != current.generation

                    || current.generation
                    != trackingGeneration) {

                return false;
            }

            if (!previousEligible ||
                    !current.walkingEligible) {

                return false;
            }

            if (previousTimestampNs <= 0L

                    || current.sensorTimestampNs
                    <= previousTimestampNs) {

                return false;
            }

            if (!activeCameraSessions.isEmpty()) {

                return false;
            }

            return true;
        }
    }

    // =====================================
    // SHARED ACTIVE CALORIE FORMULA
    // =====================================

    public static double calculateActiveCalories(
            double met,
            double weightKg,
            double durationMinutes) {

        return WorkoutMetrics.calculateActiveCalories(
                met,
                weightKg,
                durationMinutes
        );
    }

    // =====================================
    // DAILY CALORIE BREAKDOWN
    // =====================================

    public static final class DailyCalories {

        public final double walkingCalories;

        public final double dailyQuestCalories;

        public final double freestyleCalories;

        private DailyCalories(
                double walkingCalories,
                double dailyQuestCalories,
                double freestyleCalories) {

            this.walkingCalories =
                    sanitizeCalories(walkingCalories);

            this.dailyQuestCalories =
                    sanitizeCalories(dailyQuestCalories);

            this.freestyleCalories =
                    sanitizeCalories(freestyleCalories);
        }

        public double getWorkoutCalories() {

            return dailyQuestCalories
                    + freestyleCalories;
        }

        public double getTotalCalories() {

            return walkingCalories
                    + dailyQuestCalories
                    + freestyleCalories;
        }

        public int getRoundedTotalCalories() {

            return (int) Math.min(
                    Integer.MAX_VALUE,
                    Math.round(getTotalCalories())
            );
        }
    }

    // =====================================
    // READ DAILY CALORIE DATA
    // =====================================

    // IMPORTANT:
    // Combined results should only be connected
    // to the dashboard after workout-aware step
    // tracking has been integrated.
    //
    // Historical data recorded before integration
    // may still contain overlapping estimates.

    public static DailyCalories getCaloriesForDay(
            Context context,
            ActivityStepTracker stepTracker,
            String date) {

        if (!UserStorage.hasAuthenticatedUser()
                || date == null
                || date.isEmpty()) {

            return new DailyCalories(
                    0.0,
                    0.0,
                    0.0
            );
        }

        double walkingCalories =
                stepTracker != null
                        && stepTracker.isCurrentTrackerUser()

                        ? stepTracker.getWalkingCaloriesForDay(
                        date
                )

                        : 0.0;

        double dailyQuestCalories =
                WorkoutMetrics.getDailyQuestCaloriesForDay(
                        context,
                        date
                );

        double freestyleCalories =
                WorkoutMetrics.getFreestyleCaloriesForDay(
                        context,
                        date
                );

        return new DailyCalories(
                walkingCalories,
                dailyQuestCalories,
                freestyleCalories
        );
    }

    // =====================================
    // READ TODAY'S CALORIE DATA
    // =====================================

    public static DailyCalories getTodayCalories(
            Context context,
            ActivityStepTracker stepTracker) {

        return getCaloriesForDay(
                context,
                stepTracker,
                todayKey()
        );
    }

    // =====================================
    // INDIVIDUAL CALORIE SOURCES
    // =====================================

    public static double getTodayWalkingCalories(
            ActivityStepTracker stepTracker) {

        if (stepTracker == null
                || !stepTracker.isCurrentTrackerUser()) {

            return 0.0;
        }

        return sanitizeCalories(
                stepTracker.getTodayWalkingCalories()
        );
    }

    public static double getTodayDailyQuestCalories(
            Context context) {

        return sanitizeCalories(
                WorkoutMetrics.getTodayDailyQuestCalories(
                        context
                )
        );
    }

    public static double getTodayFreestyleCalories(
            Context context) {

        return sanitizeCalories(
                WorkoutMetrics.getTodayFreestyleCalories(
                        context
                )
        );
    }

    // =====================================
    // WORKOUT DATA AVAILABILITY
    // =====================================

    public static boolean hasTodayCalorieData(
            Context context,
            ActivityStepTracker stepTracker) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        boolean hasWalkingData =
                stepTracker != null
                        && stepTracker.isCurrentTrackerUser()
                        && stepTracker.hasTodaySample();

        boolean hasWorkoutData =
                WorkoutMetrics.hasTodayWorkoutData(
                        context
                );

        return hasWalkingData || hasWorkoutData;
    }

    // =====================================
    // SANITIZE CALORIE DATA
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

    private static String todayKey() {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(new Date());
    }
}
