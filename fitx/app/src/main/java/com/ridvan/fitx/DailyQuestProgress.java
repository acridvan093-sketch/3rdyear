package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;

public final class DailyQuestProgress {

    public static final int QUEST_REWARD_XP = 25;

    // STORAGE KEYS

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

    // ACCOUNT-SPECIFIC STORAGE

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREFS_NAME
        );
    }

    // DATE HELPERS

    private static String dateKey(Calendar date) {

        return QuestCycleManager.getDateKey(date);
    }

    private static Calendar getActiveQuestDay(
            Context context) {

        boolean maintenance =
                WorkoutPlanManager
                        .getDailyPlan(context)
                        .maintenance;

        return QuestCycleManager.getCurrentCycle(
                context,
                maintenance
        );
    }

    // COMPLETION HISTORY

    public static boolean isCompletedOn(
            Context context,
            Calendar date) {

        return isCompletedForKey(
                context,
                dateKey(date)
        );
    }

    public static boolean isCompletedForKey(
            Context context,
            String cycleKey) {

        if (cycleKey == null ||
                cycleKey.isEmpty()) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context);

        if (preferences.getBoolean(
                COMPLETED_PREFIX + cycleKey,
                false
        )) {

            return true;
        }

        return cycleKey.equals(
                preferences.getString(
                        KEY_COMPLETION_DATE,
                        ""
                )
        );
    }

    public static String getLastCompletedCycleKey(
            Context context) {

        return prefs(context).getString(
                KEY_COMPLETION_DATE,
                ""
        );
    }

    // CURRENT QUEST COMPLETION

    public static boolean isCompletedToday(
            Context context) {

        String cycleKey =
                WorkoutPlanManager
                        .getCurrentQuestKey(context);

        if (isCompletedForKey(
                context,
                cycleKey
        )) {

            return true;
        }

        String lastCompleted =
                getLastCompletedCycleKey(context);

        return !lastCompleted.isEmpty()

                && cycleKey.compareTo(
                lastCompleted
        ) <= 0;
    }

    // VERIFIED QUEST COMPLETION

    public static int completeQuest(
            Context context,
            WorkoutSessionManager session) {

        if (session == null

                || !session.isCurrentSessionUser()

                || session.isExpired()

                || session.hasClockManipulationDetected()

                || !session.isDailyQuestComplete()) {

            return 0;
        }

        String uid =
                session.getSessionUserUid();

        WorkoutPlanManager.DailyPlan plan =
                session.getPlan();

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return 0;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return 0;
        }

        if (!WorkoutPlanManager.isActivePlan(
                context,
                plan
        )) {

            return 0;
        }

        int earnedXp;

        synchronized (DailyQuestProgress.class) {

            if (!session.isCurrentSessionUser()

                    || session.isExpired()

                    || !AccountDeletionState.isAccountActive(
                    context,
                    uid
            )) {

                return 0;
            }

            earnedXp = awardQuest(
                    context,
                    uid,
                    plan,
                    session.startedWithinWorkoutWindow()
            );
        }

        if (earnedXp > 0

                && AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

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

    // LEGACY COMPLETION METHOD

    @Deprecated
    public static int completeQuest(
            Context context) {

        return 0;
    }

    // RECOVER MAINTENANCE REWARD

    public static int recoverMaintenanceReward(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        String uid =
                UserStorage.getCurrentUserId();

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return 0;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return 0;
        }

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(
                        context
                );

        if (!plan.maintenance

                || !MaintenanceProgress.isReady(
                context,
                plan
        )) {

            return 0;
        }

        int earnedXp;

        synchronized (DailyQuestProgress.class) {

            if (!AccountDeletionState.isAccountActive(
                    context,
                    uid
            )) {

                return 0;
            }

            earnedXp = awardQuest(
                    context,
                    uid,
                    plan,
                    true
            );
        }

        if (earnedXp > 0

                && AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            DailyReminderScheduler
                    .onDailyQuestCompleted(context);
        }

        return earnedXp;
    }

    // SAVE XP, TROPHIES AND STREAK

    private static int awardQuest(
            Context context,
            String uid,
            WorkoutPlanManager.DailyPlan plan,
            boolean startedWithinWindow) {

        if (plan == null

                || !AccountDeletionState.isAccountActive(
                context,
                uid
        )

                || !TimeSecurityManager.canEarnRewards(
                context
        )) {

            return 0;
        }

        long completionTime =
                System.currentTimeMillis();

        Calendar completionDay =
                QuestCycleManager.getCurrentCycle(
                        context,
                        plan.maintenance
                );

        String completionDate =
                dateKey(completionDay);

        if (!plan.dateKey.equals(completionDate)) {

            return 0;
        }

        SharedPreferences preferences =
                UserStorage.getPreferencesForUser(
                        context,
                        PREFS_NAME,
                        uid
                );

        String lastCompleted =
                preferences.getString(
                        KEY_COMPLETION_DATE,
                        ""
                );

        // DUPLICATE REWARD PROTECTION

        if (preferences.getBoolean(
                COMPLETED_PREFIX + completionDate,
                false
        )) {

            return 0;
        }

        if (!lastCompleted.isEmpty()

                && completionDate.compareTo(
                lastCompleted
        ) <= 0) {

            return 0;
        }

        long lastCompletionTime =
                preferences.getLong(
                        KEY_COMPLETION_TIME,
                        0L
                );

        if (completionTime < lastCompletionTime) {

            return 0;
        }

        // REWARD CALCULATION

        boolean fullReward =
                plan.maintenance
                        || startedWithinWindow;

        int earnedXp =
                fullReward

                        ? DailyGoalsPreferences.ON_TIME_XP

                        : DailyGoalsPreferences.OUTSIDE_WINDOW_XP;

        int trophyPoints =
                fullReward

                        ? TrophyManager.ON_TIME_QUEST_POINTS

                        : TrophyManager.OUTSIDE_QUEST_POINTS;

        int currentTotal = Math.max(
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

        // STREAK CALCULATION

        Calendar previousDay =
                (Calendar) completionDay.clone();

        previousDay.add(
                Calendar.DAY_OF_YEAR,
                -1
        );

        int previousStreak = 0;

        while (previousStreak < 3650) {

            String previousKey =
                    dateKey(previousDay);

            boolean completed =
                    preferences.getBoolean(
                            COMPLETED_PREFIX + previousKey,
                            false
                    )

                            || previousKey.equals(
                            lastCompleted
                    );

            if (!completed) {

                break;
            }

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

        // FINAL SECURITY VALIDATION

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )

                || !TimeSecurityManager.canEarnRewards(
                context
        )

                || !plan.isCurrentCycle(context)) {

            return 0;
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return 0;
        }

        // ATOMIC REWARD STORAGE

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
                        COMPLETED_PREFIX + completionDate,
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
                        DAILY_XP_PREFIX + completionDate,
                        earnedXp
                )

                .putInt(
                        DAILY_TROPHY_PREFIX + completionDate,
                        trophyPoints
                )

                .commit();

        return saved ? earnedXp : 0;
    }

    // TROPHY HISTORY

    public static int getTrophyPointsOn(
            Context context,
            Calendar date) {

        if (!isCompletedOn(context, date)) {

            return 0;
        }

        SharedPreferences preferences =
                prefs(context);

        String trophyKey =
                DAILY_TROPHY_PREFIX + dateKey(date);

        if (preferences.contains(trophyKey)) {

            int points =
                    preferences.getInt(
                            trophyKey,
                            0
                    );

            return Math.max(
                    0,
                    Math.min(
                            TrophyManager.ON_TIME_QUEST_POINTS,
                            points
                    )
            );
        }

        int historicalXp =
                getXpEarnedOn(context, date);

        if (historicalXp ==
                DailyGoalsPreferences.ON_TIME_XP) {

            return TrophyManager.ON_TIME_QUEST_POINTS;
        }

        if (historicalXp ==
                DailyGoalsPreferences.OUTSIDE_WINDOW_XP) {

            return TrophyManager.OUTSIDE_QUEST_POINTS;
        }

        return 0;
    }

    public static int getCurrentQuestTrophyPoints(
            Context context) {

        return getTrophyPointsOn(
                context,
                getActiveQuestDay(context)
        );
    }

    // LIFETIME XP

    public static int getTotalXp(
            Context context) {

        return Math.max(
                0,
                prefs(context).getInt(
                        KEY_TOTAL_XP,
                        0
                )
        );
    }

    // DAILY XP HISTORY

    public static int getXpEarnedOn(
            Context context,
            Calendar date) {

        String key =
                DAILY_XP_PREFIX + dateKey(date);

        SharedPreferences preferences =
                prefs(context);

        if (preferences.contains(key)) {

            return Math.max(
                    0,
                    preferences.getInt(key, 0)
            );
        }

        return isCompletedOn(context, date)

                ? QUEST_REWARD_XP

                : 0;
    }

    public static int getTodayXp(
            Context context) {

        return getXpEarnedOn(
                context,
                getActiveQuestDay(context)
        );
    }

    // WEEKLY XP

    public static int getWeeklyXp(
            Context context) {

        Calendar day =
                Calendar.getInstance();

        int daysSinceMonday =
                (day.get(Calendar.DAY_OF_WEEK) + 5) % 7;

        day.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        int total = 0;

        for (int i = 0; i <= daysSinceMonday; i++) {

            total += getXpEarnedOn(context, day);

            day.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return total;
    }

    // CURRENT STREAK

    public static int getCurrentStreak(
            Context context) {

        Calendar day =
                getActiveQuestDay(context);

        if (!isCompletedOn(context, day)) {

            day.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        int streak = 0;

        while (streak < 3650

                && isCompletedOn(context, day)) {

            streak++;

            day.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        return streak;
    }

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

    public static long getLastCompletionTime(
            Context context) {

        return prefs(context).getLong(
                KEY_COMPLETION_TIME,
                0L
        );
    }

    // QUEST RESET

    public static long getNextResetTime(
            Context context) {

        boolean maintenance =
                WorkoutPlanManager
                        .getDailyPlan(context)
                        .maintenance;

        return QuestCycleManager.getNextResetTime(
                context,
                maintenance
        );
    }

    public static long getMillisUntilNextDay(
            Context context) {

        boolean maintenance =
                WorkoutPlanManager
                        .getDailyPlan(context)
                        .maintenance;

        return QuestCycleManager.getRemainingResetTime(
                context,
                maintenance
        );
    }

    public static String getResetCountdown(
            Context context) {

        return QuestCycleManager.formatCountdown(
                getMillisUntilNextDay(context)
        );
    }

    // LEGACY MIDNIGHT COUNTDOWN

    @Deprecated
    public static long getMillisUntilNextDay() {

        Calendar now =
                Calendar.getInstance();

        Calendar nextDay =
                (Calendar) now.clone();

        nextDay.add(Calendar.DAY_OF_YEAR, 1);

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

    @Deprecated
    public static String getResetCountdown() {

        return QuestCycleManager.formatCountdown(
                getMillisUntilNextDay()
        );
    }

    // ACCOUNT DELETION STORAGE BARRIER

    public static synchronized void awaitStorageIdle() {
    }
}