package com.ridvan.fitx;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public final class QuestCycleManager {

    private static final int MIDNIGHT = 0;

    private static final int MINUTES_PER_DAY = 1440;

    private QuestCycleManager() {
    }

    // =====================================
    // ACCOUNT VALIDATION
    // =====================================

    private static boolean isActiveAccount(
            Context context) {

        return AccountDeletionState
                .isCurrentAccountActive(context);
    }

    // =====================================
    // DEVICE TIME VALIDATION
    // =====================================

    private static boolean hasValidDeviceTime(
            Context context) {

        return isActiveAccount(context)

                && TimeSecurityManager
                .canEarnRewards(context);
    }

    // =====================================
    // GET SAFE TIME REFERENCE
    // =====================================

    private static long getSafeReferenceTime(
            Context context,
            boolean validTime) {

        if (validTime) {

            return System.currentTimeMillis();
        }

        // During invalid device time, use
        // the last accepted timestamp.
        //
        // Do not advance quest cycles using
        // a suspicious wall-clock timestamp.

        long lastValidTime =
                TimeSecurityManager.getLastValidTime(
                        context
                );

        if (lastValidTime > 0L) {

            return lastValidTime;
        }

        // If no valid reference exists,
        // use the latest saved quest reward.

        long lastCompletionTime =
                DailyQuestProgress.getLastCompletionTime(
                        context
                );

        if (lastCompletionTime > 0L) {

            return lastCompletionTime;
        }

        // No trusted timestamp is available.
        // The caller must not start or reward
        // a workout using this reference.

        return 0L;
    }

    // =====================================
    // GET CURRENT QUEST CYCLE
    // =====================================

    public static Calendar getCurrentCycle(
            Context context,
            boolean maintenance) {

        if (!isActiveAccount(context)) {

            throw new IllegalStateException(
                    "Workout account unavailable"
            );
        }

        String uid =
                UserStorage.getCurrentUserId();

        boolean validTime =
                hasValidDeviceTime(context);

        long referenceTime =
                getSafeReferenceTime(
                        context,
                        validTime
                );

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            throw new IllegalStateException(
                    "Workout account has changed"
            );
        }

        if (referenceTime <= 0L) {

            throw new IllegalStateException(
                    "No valid device time reference available"
            );
        }

        // =====================================
        // MAINTENANCE MODE
        // =====================================

        if (maintenance) {

            return calculateCycle(

                    referenceTime,

                    MIDNIGHT
            );
        }

        // =====================================
        // PENDING REGULAR WORKOUT SCHEDULE
        // =====================================

        if (DailyGoalsPreferences
                .hasPendingWorkoutWindow(context)) {

            long effectiveTime =
                    DailyGoalsPreferences
                            .getPendingEffectiveTime(
                                    context
                            );

            // Activate only when the actual
            // device time has been validated.

            if (validTime

                    && effectiveTime > 0L

                    && referenceTime >= effectiveTime

                    && AccountDeletionState
                    .isAccountActive(context, uid)

                    && hasValidDeviceTime(context)) {

                DailyGoalsPreferences
                        .activatePendingWorkoutWindow(
                                context
                        );
            }

            // Check again because successful
            // activation removes pending data.

            if (DailyGoalsPreferences
                    .hasPendingWorkoutWindow(context)) {

                return getPreservedPendingCycle(

                        context,

                        effectiveTime,

                        referenceTime
                );
            }
        }

        // =====================================
        // REGULAR QUEST CYCLE
        // =====================================

        int startMinutes =
                DailyGoalsPreferences.getStartTime(
                        context
                );

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            throw new IllegalStateException(
                    "Workout account has changed"
            );
        }

        return calculateCycle(

                referenceTime,

                startMinutes
        );
    }

    // =====================================
    // PRESERVE EXISTING CYCLE DURING
    // PENDING SCHEDULE CHANGES
    // =====================================

    private static Calendar getPreservedPendingCycle(
            Context context,
            long effectiveTime,
            long referenceTime) {

        long previousCycleStart =
                DailyGoalsPreferences
                        .getPendingPreviousCycleStart(
                                context
                        );

        if (previousCycleStart > 0L) {

            Calendar previousCycle =
                    Calendar.getInstance();

            previousCycle.setTimeInMillis(
                    previousCycleStart
            );

            return previousCycle;
        }

        // Recovery fallback for pending
        // schedules saved by an older version.

        int oldStart =
                DailyGoalsPreferences.getStartTime(
                        context
                );

        if (effectiveTime > 0L) {

            Calendar previousCycle =
                    Calendar.getInstance();

            previousCycle.setTimeInMillis(
                    effectiveTime
            );

            previousCycle.add(

                    Calendar.DAY_OF_YEAR,

                    -1
            );

            setTimeOfDay(

                    previousCycle,

                    oldStart
            );

            if (previousCycle.getTimeInMillis()
                    <= referenceTime) {

                return previousCycle;
            }
        }

        return calculateCycle(

                referenceTime,

                oldStart
        );
    }

    // =====================================
    // CALCULATE CYCLE FOR A GIVEN TIMESTAMP
    // =====================================

    public static Calendar getCycleForTime(
            Context context,
            long timestamp,
            boolean maintenance) {

        if (!isActiveAccount(context)) {

            throw new IllegalStateException(
                    "Workout account unavailable"
            );
        }

        // This method is read-only.
        //
        // It does not activate pending schedules
        // or authorize rewards for historical
        // or future timestamps.

        int startMinutes =

                maintenance

                        ? MIDNIGHT

                        : DailyGoalsPreferences
                          .getStartTime(context);

        return calculateCycle(

                timestamp,

                startMinutes
        );
    }

    // =====================================
    // CALCULATE LOGICAL QUEST CYCLE
    // =====================================

    private static Calendar calculateCycle(
            long timestamp,
            int startMinutes) {

        Calendar current =
                Calendar.getInstance();

        current.setTimeInMillis(
                timestamp
        );

        Calendar cycle =
                (Calendar) current.clone();

        setTimeOfDay(

                cycle,

                startMinutes
        );

        // Before today's scheduled start,
        // the previous quest remains active.

        if (current.before(cycle)) {

            cycle.add(

                    Calendar.DAY_OF_YEAR,

                    -1
            );

            setTimeOfDay(

                    cycle,

                    startMinutes
            );
        }

        return cycle;
    }

    // =====================================
    // SET LOCAL TIME OF DAY
    // =====================================

    private static void setTimeOfDay(
            Calendar calendar,
            int minutes) {

        int safeMinutes =
                Math.max(

                        0,

                        Math.min(

                                MINUTES_PER_DAY - 1,

                                minutes
                        )
                );

        calendar.set(

                Calendar.HOUR_OF_DAY,

                safeMinutes / 60
        );

        calendar.set(

                Calendar.MINUTE,

                safeMinutes % 60
        );

        calendar.set(
                Calendar.SECOND,
                0
        );

        calendar.set(
                Calendar.MILLISECOND,
                0
        );
    }

    // =====================================
    // CURRENT QUEST CYCLE IDENTIFIER
    // =====================================

    public static String getCurrentCycleKey(
            Context context,
            boolean maintenance) {

        return getDateKey(

                getCurrentCycle(

                        context,

                        maintenance
                )
        );
    }

    // =====================================
    // CALENDAR DATE IDENTIFIER
    // =====================================

    public static String getDateKey(
            Calendar calendar) {

        if (calendar == null) {

            return "";
        }

        SimpleDateFormat formatter =
                new SimpleDateFormat(

                        "yyyy-MM-dd",

                        Locale.US
                );

        formatter.setTimeZone(

                calendar.getTimeZone()
        );

        return formatter.format(

                calendar.getTime()
        );
    }

    // =====================================
    // VALIDATE ACTIVE QUEST CYCLE
    // =====================================

    public static boolean isCurrentCycle(
            Context context,
            String cycleKey,
            boolean maintenance) {

        if (cycleKey == null

                || cycleKey.isEmpty()

                || !hasValidDeviceTime(context)) {

            return false;
        }

        try {

            String uid =
                    UserStorage.getCurrentUserId();

            String currentCycleKey =
                    getCurrentCycleKey(

                            context,

                            maintenance
                    );

            return cycleKey.equals(
                    currentCycleKey
            )

                    && AccountDeletionState
                    .isAccountActive(

                            context,

                            uid
                    )

                    && hasValidDeviceTime(
                    context
            );

        } catch (RuntimeException exception) {

            return false;
        }
    }

    // =====================================
    // NEXT QUEST RESET TIMESTAMP
    // =====================================

    public static long getNextResetTime(
            Context context,
            boolean maintenance) {

        if (!hasValidDeviceTime(context)) {

            return -1L;
        }

        String uid =
                UserStorage.getCurrentUserId();

        Calendar currentCycle =
                getCurrentCycle(

                        context,

                        maintenance
                );

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return -1L;
        }

        // =====================================
        // PENDING SCHEDULE RESET
        // =====================================

        if (!maintenance

                && DailyGoalsPreferences
                .hasPendingWorkoutWindow(context)) {

            long effectiveTime =
                    DailyGoalsPreferences
                            .getPendingEffectiveTime(
                                    context
                            );

            if (effectiveTime >
                    System.currentTimeMillis()) {

                return hasValidDeviceTime(context)

                        ? effectiveTime

                        : -1L;
            }

            // Activation should already have
            // occurred inside getCurrentCycle().
            //
            // If the pending schedule remains
            // overdue, do not invent a reset.

            return -1L;
        }

        // =====================================
        // NORMAL NEXT-DAY RESET
        // =====================================

        Calendar nextReset =
                (Calendar) currentCycle.clone();

        nextReset.add(

                Calendar.DAY_OF_YEAR,

                1
        );

        int resetMinutes =

                maintenance

                        ? MIDNIGHT

                        : DailyGoalsPreferences
                          .getStartTime(context);

        setTimeOfDay(

                nextReset,

                resetMinutes
        );

        if (!hasValidDeviceTime(context)

                || !AccountDeletionState.isAccountActive(

                context,

                uid
        )) {

            return -1L;
        }

        return nextReset.getTimeInMillis();
    }

    // =====================================
    // REMAINING RESET TIME
    // =====================================

    public static long getRemainingResetTime(
            Context context,
            boolean maintenance) {

        if (!hasValidDeviceTime(context)) {

            return -1L;
        }

        long nextReset =
                getNextResetTime(

                        context,

                        maintenance
                );

        if (nextReset <= 0L) {

            return -1L;
        }

        long remaining =

                nextReset

                        - System.currentTimeMillis();

        if (!hasValidDeviceTime(context)) {

            return -1L;
        }

        return Math.max(

                0L,

                remaining
        );
    }

    // =====================================
    // FORMATTED QUEST COUNTDOWN
    // =====================================

    public static String getResetCountdown(
            Context context,
            boolean maintenance) {

        long remaining =
                getRemainingResetTime(

                        context,

                        maintenance
                );

        return formatCountdown(
                remaining
        );
    }

    // =====================================
    // FORMAT COUNTDOWN DURATION
    // =====================================

    public static String formatCountdown(
            long remainingMillis) {

        // Negative values indicate unavailable
        // or restricted countdown information.

        if (remainingMillis < 0L) {

            return "--:--:--";
        }

        long totalSeconds =
                remainingMillis / 1000L;

        if (remainingMillis % 1000L != 0L) {

            totalSeconds++;
        }

        long hours =
                totalSeconds / 3600L;

        long minutes =

                (totalSeconds % 3600L)

                        / 60L;

        long seconds =
                totalSeconds % 60L;

        return String.format(

                Locale.US,

                "%02d:%02d:%02d",

                hours,

                minutes,

                seconds
        );
    }
}