package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public final class TrophyManager {

    private static final String PREFS_NAME =
            "fitx_trophies";

    private static final String FREESTYLE_PREFIX =
            "freestyle_reward_";

    public static final int ON_TIME_QUEST_POINTS = 2;
    public static final int OUTSIDE_QUEST_POINTS = 1;
    public static final int FREESTYLE_POINTS = 2;

    public static final int MAX_DAILY_POINTS = 4;
    public static final int MAX_WEEKLY_POINTS = 28;

    private TrophyManager() {
    }

    private static SharedPreferences prefs(Context context) {

        return context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );
    }

    private static String dateKey(Calendar day) {

        SimpleDateFormat formatter =
                new SimpleDateFormat(
                        "yyyy-MM-dd",
                        Locale.US
                );

        formatter.setTimeZone(day.getTimeZone());

        return formatter.format(day.getTime());
    }

    // =====================================
    // FREESTYLE TROPHY STATUS
    // =====================================

    public static boolean hasEarnedFreestyleTrophyToday(
            Context context) {

        return getFreestylePointsOn(
                context,
                Calendar.getInstance()
        ) > 0;
    }

    public static int getFreestylePointsOn(
            Context context,
            Calendar day) {

        boolean earned = prefs(context).getBoolean(
                FREESTYLE_PREFIX + dateKey(day),
                false
        );

        return earned ? FREESTYLE_POINTS : 0;
    }

    // =====================================
    // AWARD FREESTYLE TROPHY
    // =====================================

    public static synchronized boolean awardFreestyleTrophy(
            Context context,
            int previousBest,
            int result,
            boolean newBest) {

        // A genuine improvement is required.
        // First-ever records establish a baseline.

        if (!newBest ||
                previousBest <= 0 ||
                result <= previousBest) {

            return false;
        }

        Calendar today = Calendar.getInstance();

        SharedPreferences preferences = prefs(context);

        String rewardKey =
                FREESTYLE_PREFIX + dateKey(today);

        // Only one reward across ALL exercises today.

        if (preferences.getBoolean(rewardKey, false)) {
            return false;
        }

        return preferences.edit()
                .putBoolean(rewardKey, true)
                .commit();
    }

    // =====================================
    // DAILY TROPHY TOTAL
    // =====================================

    public static int getDailyTrophyPoints(
            Context context,
            Calendar day) {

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

        return questPoints + freestylePoints;
    }

    public static int getTodayTrophyPoints(
            Context context) {

        return getDailyTrophyPoints(
                context,
                Calendar.getInstance()
        );
    }

    // =====================================
    // WEEKLY TROPHY TOTAL
    // =====================================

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

        Calendar day = (Calendar) today.clone();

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

            day.add(Calendar.DAY_OF_YEAR, 1);
        }

        return total;
    }

    // =====================================
    // DISPLAY FORMAT
    // =====================================

    public static String formatTrophies(int points) {

        points = Math.max(0, points);

        if (points % 2 == 0) {
            return String.valueOf(points / 2);
        }

        return (points / 2) + ".5";
    }

    public static String getTrophyLabel(int points) {

        return formatTrophies(points)
                + (points == 2 ? " trophy" : " trophies");
    }
}