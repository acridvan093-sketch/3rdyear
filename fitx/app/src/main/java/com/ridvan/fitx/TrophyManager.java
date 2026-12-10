package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;

public final class TrophyManager {

    // STORAGE KEYS

    private static final String PREFS_NAME =
            "fitx_trophies";

    private static final String FREESTYLE_PREFIX =
            "freestyle_reward_";

    private static final String KEY_LAST_FREESTYLE_DATE =
            "last_freestyle_reward_date";

    private static final String KEY_LAST_FREESTYLE_TIME =
            "last_freestyle_reward_time";

    // TROPHY REWARD VALUES

    public static final int ON_TIME_QUEST_POINTS = 2;

    public static final int OUTSIDE_QUEST_POINTS = 1;

    public static final int FREESTYLE_POINTS = 2;

    public static final int MAX_DAILY_POINTS = 4;

    public static final int MAX_WEEKLY_POINTS = 28;

    private TrophyManager() {
    }

    // ACCOUNT-SPECIFIC STORAGE

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREFS_NAME
        );
    }

    // DATE IDENTIFIER

    private static String dateKey(Calendar day) {

        return QuestCycleManager.getDateKey(day);
    }

    // FREESTYLE TROPHY STATUS

    public static boolean hasEarnedFreestyleTrophyToday(
            Context context) {

        return getFreestylePointsOn(
                context,
                Calendar.getInstance()
        ) > 0;
    }

    // HISTORICAL FREESTYLE POINTS

    public static int getFreestylePointsOn(
            Context context,
            Calendar day) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        boolean earned = prefs(context).getBoolean(
                FREESTYLE_PREFIX + dateKey(day),
                false
        );

        return earned

                ? FREESTYLE_POINTS

                : 0;
    }

    // AWARD FREESTYLE TROPHY

    public static synchronized boolean
    awardFreestyleTrophy(
            Context context,
            int previousBest,
            int result,
            boolean newBest) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return awardFreestyleTrophy(
                context,
                previousBest,
                result,
                newBest,
                uid
        );
    }

    // EXPLICIT WORKOUT OWNER

    public static synchronized boolean
    awardFreestyleTrophy(
            Context context,
            int previousBest,
            int result,
            boolean newBest,
            String uid) {

        // First-ever records establish a baseline.
        // A genuine improvement is required.

        if (!newBest

                || previousBest <= 0

                || result <= previousBest) {

            return false;
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        // PERSISTENT DEVICE TIME VALIDATION

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        long now =
                System.currentTimeMillis();

        Calendar today =
                Calendar.getInstance();

        today.setTimeInMillis(now);

        String todayKey =
                dateKey(today);

        SharedPreferences preferences =
                UserStorage.getPreferencesForUser(
                        context,
                        PREFS_NAME,
                        uid
                );

        String rewardKey =
                FREESTYLE_PREFIX + todayKey;

        // ONE FREESTYLE REWARD PER DATE

        if (preferences.getBoolean(
                rewardKey,
                false
        )) {

            return false;
        }

        // BACKWARD DATE PROTECTION

        String lastRewardDate =
                preferences.getString(
                        KEY_LAST_FREESTYLE_DATE,
                        ""
                );

        if (!lastRewardDate.isEmpty()

                && todayKey.compareTo(
                lastRewardDate
        ) <= 0) {

            return false;
        }

        long lastRewardTime =
                preferences.getLong(
                        KEY_LAST_FREESTYLE_TIME,
                        0L
                );

        if (now < lastRewardTime) {

            return false;
        }

        // FINAL SECURITY VALIDATION

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        if (!todayKey.equals(
                dateKey(Calendar.getInstance())
        )) {

            return false;
        }

        // ATOMIC TROPHY STORAGE

        return preferences.edit()

                .putBoolean(
                        rewardKey,
                        true
                )

                .putString(
                        KEY_LAST_FREESTYLE_DATE,
                        todayKey
                )

                .putLong(
                        KEY_LAST_FREESTYLE_TIME,
                        now
                )

                .commit();
    }

    // CURRENT QUEST TROPHY POINTS

    public static int getCurrentQuestTrophyPoints(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        return DailyQuestProgress
                .getCurrentQuestTrophyPoints(
                        context
                );
    }

    // CURRENT FREESTYLE TROPHY POINTS

    public static int getTodayFreestylePoints(
            Context context) {

        return getFreestylePointsOn(
                context,
                Calendar.getInstance()
        );
    }

    // DAILY TROPHY HISTORY

    public static int getDailyTrophyPoints(
            Context context,
            Calendar day) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        int questPoints =
                DailyQuestProgress.getTrophyPointsOn(
                        context,
                        day
                );

        int freestylePoints =
                getFreestylePointsOn(
                        context,
                        day
                );

        return Math.max(
                0,
                Math.min(
                        MAX_DAILY_POINTS,
                        questPoints + freestylePoints
                )
        );
    }

    public static int getTodayTrophyPoints(
            Context context) {

        return getDailyTrophyPoints(
                context,
                Calendar.getInstance()
        );
    }

    // WEEKLY TROPHY TOTAL

    public static int getWeeklyTrophyPoints(
            Context context) {

        return getWeeklyTrophyPoints(
                context,
                Calendar.getInstance()
        );
    }

    public static int getWeeklyTrophyPoints(
            Context context,
            Calendar today) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        Calendar day =
                (Calendar) today.clone();

        int daysSinceMonday =
                (day.get(Calendar.DAY_OF_WEEK) + 5) % 7;

        day.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        int total = 0;

        for (int i = 0; i <= daysSinceMonday; i++) {

            total += getDailyTrophyPoints(
                    context,
                    day
            );

            day.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return Math.max(
                0,
                Math.min(
                        MAX_WEEKLY_POINTS,
                        total
                )
        );
    }

    // LAST FREESTYLE REWARD INFORMATION

    public static String getLastFreestyleRewardDate(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return "";
        }

        return prefs(context).getString(
                KEY_LAST_FREESTYLE_DATE,
                ""
        );
    }

    public static long getLastFreestyleRewardTime(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0L;
        }

        return prefs(context).getLong(
                KEY_LAST_FREESTYLE_TIME,
                0L
        );
    }

    // DISPLAY FORMATTING

    public static String formatTrophies(int points) {

        points = Math.max(0, points);

        if (points % 2 == 0) {

            return String.valueOf(points / 2);
        }

        return (points / 2) + ".5";
    }

    public static String getTrophyLabel(int points) {

        return formatTrophies(points)

                + (points == 2

                ? " trophy"

                : " trophies");
    }

    // ACCOUNT DELETION STORAGE BARRIER

    public static synchronized void awaitStorageIdle() {
    }
}