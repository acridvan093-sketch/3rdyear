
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

    // Existing keys: do not rename.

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

    // Daily XP history.

    private static final String DAILY_XP_PREFIX =
            "daily_xp_";

    private DailyQuestProgress() {
    }

    // =====================================
    // DATE HELPERS
    // =====================================

    private static String dateKey(Date date) {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(date);
    }

    private static SharedPreferences prefs(
            Context context) {

        return context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );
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
                false
        )) {

            return true;
        }

        // Backward compatibility.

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
    // SAVE COMPLETION AND AWARD XP
    // =====================================

    public static synchronized int completeQuest(
            Context context) {

        long completionTime =
                System.currentTimeMillis();

        Calendar completionDay =
                Calendar.getInstance();

        completionDay.setTimeInMillis(
                completionTime
        );

        // Prevent duplicate XP rewards.

        if (isCompletedOn(
                context,
                completionDay
        )) {

            return 0;
        }

        SharedPreferences preferences =
                prefs(context);

        String completionDate =
                dateKey(completionDay.getTime());

        // =====================================
        // DYNAMIC XP REWARD
        // =====================================

        boolean completedWithinWindow =
                DailyGoalsPreferences
                        .isWithinWorkoutWindow(
                                context,
                                completionTime
                        );

        int earnedXp = completedWithinWindow
                ? DailyGoalsPreferences.ON_TIME_XP
                : DailyGoalsPreferences.OUTSIDE_WINDOW_XP;

        int currentTotal =
                preferences.getInt(
                        KEY_TOTAL_XP,
                        0
                );

        int newTotal =
                currentTotal + earnedXp;

        // =====================================
        // CALCULATE CURRENT STREAK
        // =====================================

        Calendar previousDay =
                (Calendar) completionDay.clone();

        previousDay.add(
                Calendar.DAY_OF_YEAR,
                -1
        );

        int consecutivePreviousDays = 0;

        while (consecutivePreviousDays < 3650 &&
                isCompletedOn(context, previousDay)) {

            consecutivePreviousDays++;

            previousDay.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        int newStreak =
                consecutivePreviousDays + 1;

        int previousMax =
                preferences.getInt(
                        KEY_MAX_STREAK,
                        0
                );

        int newMax =
                Math.max(
                        previousMax,
                        newStreak
                );

        // =====================================
        // SAVE QUEST PROGRESS
        // =====================================

        preferences.edit()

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

                .apply();

        // Today's quest is now completed.
        // Workout window editing becomes available.

        return earnedXp;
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
                dateKey(date.getTime());

        SharedPreferences preferences =
                prefs(context);

        String xpKey =
                DAILY_XP_PREFIX + key;

        if (preferences.contains(xpKey)) {

            return preferences.getInt(
                    xpKey,
                    0
            );
        }

        // Previous app versions awarded
        // a fixed 25 XP for completed quests.

        return isCompletedOn(context, date)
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

        int dayOfWeek =
                day.get(Calendar.DAY_OF_WEEK);

        int daysSinceMonday =
                (dayOfWeek + 5) % 7;

        day.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        int weeklyXp = 0;

        for (int i = 0;
             i <= daysSinceMonday;
             i++) {

            weeklyXp += getXpEarnedOn(
                    context,
                    day
            );

            day.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return weeklyXp;
    }

    // =====================================
    // CURRENT STREAK
    // =====================================

    public static int getCurrentStreak(
            Context context) {

        Calendar day =
                Calendar.getInstance();

        // Keep yesterday's streak active
        // until the current day is over.

        if (!isCompletedOn(context, day)) {

            day.add(
                    Calendar.DAY_OF_YEAR,
                    -1
            );
        }

        int streak = 0;

        while (streak < 3650 &&
                isCompletedOn(context, day)) {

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

        int savedMax =
                prefs(context).getInt(
                        KEY_MAX_STREAK,
                        0
                );

        return Math.max(
                savedMax,
                getCurrentStreak(context)
        );
    }

    // =====================================
    // COMPLETION TIMESTAMP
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

        nextDay.set(
                Calendar.HOUR_OF_DAY,
                0
        );

        nextDay.set(
                Calendar.MINUTE,
                0
        );

        nextDay.set(
                Calendar.SECOND,
                0
        );

        nextDay.set(
                Calendar.MILLISECOND,
                0
        );

        return Math.max(
                0L,
                nextDay.getTimeInMillis()
                        - now.getTimeInMillis()
        );
    }

    // =====================================
    // FORMAT COUNTDOWN AS HH:MM:SS
    // =====================================

    public static String getResetCountdown() {

        long remainingMilliseconds =
                getMillisUntilNextDay();

        long totalSeconds =
                (remainingMilliseconds + 999L)
                        / 1000L;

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
