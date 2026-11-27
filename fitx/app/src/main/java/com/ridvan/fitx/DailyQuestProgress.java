package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class DailyQuestProgress {

    public static final int QUEST_REWARD_XP = 25;

    private static final String PREFS_NAME =
            "fitx_daily_quest";

    private static final String KEY_COMPLETION_DATE =
            "completion_date";

    private static final String KEY_TOTAL_XP =
            "total_xp";

    private static final String KEY_COMPLETION_TIME =
            "completion_time";

    private static final String KEY_MAX_STREAK =
            "max_streak";

    private static final String COMPLETED_PREFIX =
            "completed_";

    private static final String DAILY_XP_PREFIX =
            "daily_xp_";

    private static final String DAILY_TROPHY_PREFIX =
            "daily_trophy_points_";

    private DailyQuestProgress() {
    }

    // =====================================
    // STORAGE AND DATE HELPERS
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );
    }

    private static String dateKey(Date date) {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(date);
    }

    // =====================================
    // COMPLETION HISTORY
    // =====================================

    public static boolean isCompletedOn(
            Context context,
            Calendar date) {

        String key = dateKey(date.getTime());

        SharedPreferences preferences =
                prefs(context);

        if (preferences.getBoolean(
                COMPLETED_PREFIX + key,
                false)) {

            return true;
        }

        return key.equals(
                preferences.getString(
                        KEY_COMPLETION_DATE,
                        ""
                )
        );
    }

    public static boolean isCompletedToday(
            Context context) {

        return isCompletedOn(
                context,
                Calendar.getInstance()
        );
    }

    // =====================================
    // VALIDATED QUEST COMPLETION
    // =====================================

    public static synchronized int completeQuest(
            Context context,
            WorkoutSessionManager session) {

        if (session == null ||
                session.isExpired() ||
                !session.isDailyQuestComplete()) {

            return 0;
        }

        WorkoutPlanManager.DailyPlan plan =
                session.getPlan();

        if (!WorkoutPlanManager.isActivePlan(
                context,
                plan)) {

            return 0;
        }

        int earnedXp = awardQuest(
                context,
                plan
        );

        if (earnedXp > 0) {

            if (!plan.maintenance) {

                WorkoutPlanManager.recordCompletedQuest(
                        context,
                        plan
                );
            }

            DailyReminderScheduler
                    .onDailyQuestCompleted(context);
        }

        return earnedXp;
    }

    // Old callers must not bypass the new
    // workout completion validation.

    @Deprecated
    public static int completeQuest(
            Context context) {

        return 0;
    }

    // =====================================
    // RECOVER MAINTENANCE REWARD
    // =====================================

    public static synchronized int
    recoverMaintenanceReward(Context context) {

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(
                        context
                );

        if (!MaintenanceProgress.isReady(
                context,
                plan)) {

            return 0;
        }

        int earnedXp = awardQuest(
                context,
                plan
        );

        if (earnedXp > 0) {

            DailyReminderScheduler
                    .onDailyQuestCompleted(context);
        }

        return earnedXp;
    }

    // =====================================
    // SAVE XP, TROPHY AND STREAK
    // =====================================

    private static int awardQuest(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {

        long completionTime =
                System.currentTimeMillis();

        Calendar completionDay =
                Calendar.getInstance();

        completionDay.setTimeInMillis(
                completionTime
        );

        String completionDate =
                dateKey(completionDay.getTime());

        // Do not reward yesterday's workout.

        if (!plan.dateKey.equals(completionDate)) {

            return 0;
        }

        // Prevent duplicate daily rewards.

        if (isCompletedOn(
                context,
                completionDay)) {

            return 0;
        }

        SharedPreferences preferences =
                prefs(context);

        // Maintenance users receive the full
        // reward at any time during their day.

        boolean fullReward =
                plan.maintenance ||

                        DailyGoalsPreferences
                                .isWithinWorkoutWindow(
                                        context,
                                        completionTime
                                );

        int earnedXp =
                fullReward
                        ? DailyGoalsPreferences.ON_TIME_XP
                        : DailyGoalsPreferences.OUTSIDE_WINDOW_XP;

        int trophyPoints =
                fullReward
                        ? TrophyManager.ON_TIME_QUEST_POINTS
                        : TrophyManager.OUTSIDE_QUEST_POINTS;

        int currentTotal =
                Math.max(
                        0,
                        preferences.getInt(
                                KEY_TOTAL_XP,
                                0
                        )
                );

        int newTotal = (int) Math.min(
                Integer.MAX_VALUE,
                (long) currentTotal + earnedXp
        );

        // Calculate consecutive completed days.

        Calendar previousDay =
                (Calendar) completionDay.clone();

        previousDay.add(
                Calendar.DAY_OF_YEAR,
                -1
        );

        int previousStreak = 0;

        while (previousStreak < 3650 &&
                isCompletedOn(
                        context,
                        previousDay)) {

            previousStreak++;

            previousDay.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        int newStreak =
                previousStreak + 1;

        int newMax = Math.max(
                preferences.getInt(
                        KEY_MAX_STREAK,
                        0
                ),
                newStreak
        );

        // Save reward information together.

        boolean saved = preferences.edit()

                .putString(
                        KEY_COMPLETION_DATE,
                        completionDate
                )

                .putLong(
                        KEY_COMPLETION_TIME,
                        completionTime
                )

                .putBoolean(
                        COMPLETED_PREFIX +
                                completionDate,
                        true
                )

                .putInt(
                        KEY_TOTAL_XP,
                        newTotal
                )

                .putInt(
                        KEY_MAX_STREAK,
                        newMax
                )

                .putInt(
                        DAILY_XP_PREFIX +
                                completionDate,
                        earnedXp
                )

                .putInt(
                        DAILY_TROPHY_PREFIX +
                                completionDate,
                        trophyPoints
                )

                .commit();

        return saved ? earnedXp : 0;
    }

    // =====================================
    // TROPHY HISTORY
    // =====================================

    public static int getTrophyPointsOn(
            Context context,
            Calendar date) {

        if (!isCompletedOn(
                context,
                date)) {

            return 0;
        }

        SharedPreferences preferences =
                prefs(context);

        String trophyKey =
                DAILY_TROPHY_PREFIX +
                        dateKey(date.getTime());

        if (preferences.contains(trophyKey)) {

            return preferences.getInt(
                    trophyKey,
                    0
            );
        }

        // Compatibility with older quest history.

        int historicalXp =
                getXpEarnedOn(
                        context,
                        date
                );

        if (historicalXp == 25) {

            return TrophyManager
                    .ON_TIME_QUEST_POINTS;
        }

        if (historicalXp == 20) {

            return TrophyManager
                    .OUTSIDE_QUEST_POINTS;
        }

        return 0;
    }

    // =====================================
    // TOTAL XP
    // =====================================

    public static int getTotalXp(
            Context context) {

        return prefs(context).getInt(
                KEY_TOTAL_XP,
                0
        );
    }

    // =====================================
    // DAILY XP HISTORY
    // =====================================

    public static int getXpEarnedOn(
            Context context,
            Calendar date) {

        String key =
                DAILY_XP_PREFIX +
                        dateKey(date.getTime());

        SharedPreferences preferences =
                prefs(context);

        if (preferences.contains(key)) {

            return preferences.getInt(
                    key,
                    0
            );
        }

        return isCompletedOn(
                context,
                date)

                ? QUEST_REWARD_XP

                : 0;
    }

    public static int getTodayXp(
            Context context) {

        return getXpEarnedOn(
                context,
                Calendar.getInstance()
        );
    }

    // =====================================
    // WEEKLY XP
    // =====================================

    public static int getWeeklyXp(
            Context context) {

        Calendar day =
                Calendar.getInstance();

        int daysSinceMonday =
                (day.get(Calendar.DAY_OF_WEEK) + 5)
                        % 7;

        day.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        int total = 0;

        for (int i = 0;
             i <= daysSinceMonday;
             i++) {

            total += getXpEarnedOn(
                    context,
                    day
            );

            day.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return total;
    }

    // =====================================
    // CURRENT STREAK
    // =====================================

    public static int getCurrentStreak(
            Context context) {

        Calendar day =
                Calendar.getInstance();

        // Yesterday's streak remains active
        // until today has ended.

        if (!isCompletedOn(
                context,
                day)) {

            day.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        int streak = 0;

        while (streak < 3650 &&
                isCompletedOn(
                        context,
                        day)) {

            streak++;

            day.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        return streak;
    }

    // =====================================
    // MAXIMUM STREAK
    // =====================================

    public static int getMaxStreak(
            Context context) {

        return Math.max(

                prefs(context).getInt(
                        KEY_MAX_STREAK,
                        0
                ),

                getCurrentStreak(context)
        );
    }

    // =====================================
    // LAST COMPLETION TIME
    // =====================================

    public static long getLastCompletionTime(
            Context context) {

        return prefs(context).getLong(
                KEY_COMPLETION_TIME,
                0L
        );
    }

    // =====================================
    // RESET COUNTDOWN
    // =====================================

    public static long getMillisUntilNextDay() {

        Calendar now =
                Calendar.getInstance();

        Calendar nextDay =
                (Calendar) now.clone();

        nextDay.add(
                Calendar.DAY_OF_YEAR,
                1
        );

        nextDay.set(Calendar.HOUR_OF_DAY, 0);
        nextDay.set(Calendar.MINUTE, 0);
        nextDay.set(Calendar.SECOND, 0);
        nextDay.set(Calendar.MILLISECOND, 0);

        return Math.max(
                0L,
                nextDay.getTimeInMillis()
                        - now.getTimeInMillis()
        );
    }

    public static String getResetCountdown() {

        long totalSeconds =
                (getMillisUntilNextDay() + 999L)
                        / 1000L;

        long hours =
                totalSeconds / 3600L;

        long minutes =
                (totalSeconds % 3600L) / 60L;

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