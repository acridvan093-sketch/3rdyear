package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.Locale;

public final class DailyGoalsPreferences {

    private static final String PREF_NAME =
            "fitx_daily_goals";

    private static final String KEY_START =
            "workout_start_minutes";

    private static final String KEY_END =
            "workout_end_minutes";

    private static final String KEY_REMINDERS =
            "reminders_enabled";

    private static final String KEY_SCHEDULE_CONFIGURED =
            "workout_schedule_configured";

    public static final int DEFAULT_START = 6 * 60;
    public static final int DEFAULT_END = 9 * 60;

    public static final int MAX_WINDOW_MINUTES = 300;

    public static final int PRE_START_MINUTES = 15;

    public static final int DEADLINE_REMINDER_MINUTES = 60;

    public static final int ON_TIME_XP = 25;

    public static final int OUTSIDE_WINDOW_XP = 20;

    private DailyGoalsPreferences() {
    }

    private static SharedPreferences prefs(Context context) {

        return context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );
    }

    // =====================================
    // INITIAL SCHEDULE CONFIGURATION
    // =====================================

    public static boolean hasConfiguredWorkoutWindow(
            Context context) {

        SharedPreferences preferences = prefs(context);

        if (!preferences.contains(KEY_START)
                || !preferences.contains(KEY_END)) {

            return false;
        }

        int start = preferences.getInt(KEY_START, -1);
        int end = preferences.getInt(KEY_END, -1);

        if (!isValidWindow(start, end)) {
            return false;
        }

        // Preserve schedules explicitly saved
        // by users of older FitX versions.

        return preferences.getBoolean(
                KEY_SCHEDULE_CONFIGURED,
                true
        );
    }

    // =====================================
    // MAINTENANCE MODE
    // =====================================

    public static boolean isMaintenanceMode(
            Context context) {

        return WorkoutPlanManager
                .isMaintenanceToday(context);
    }

    // =====================================
    // WORKOUT WINDOW EDITING
    // =====================================

    public static boolean canEditWorkoutWindow(
            Context context) {

        if (isMaintenanceMode(context)) {
            return false;
        }

        // First-time configuration is allowed
        // without completing a Daily Quest.

        if (!hasConfiguredWorkoutWindow(context)) {
            return true;
        }

        // Existing schedule changes require
        // today's Daily Quest to be completed.

        return DailyQuestProgress.isCompletedToday(
                context
        );
    }

    public static String getWorkoutWindowEditHint(
            Context context) {

        if (isMaintenanceMode(context)) {

            return "Maintenance Mode is active. "
                    + "Complete your Daily Quest anytime "
                    + "before midnight.";
        }

        if (!hasConfiguredWorkoutWindow(context)) {

            return "Choose your first workout window. "
                    + "Your schedule will apply today.";
        }

        if (canEditWorkoutWindow(context)) {

            return "You can now change your workout window. "
                    + "Your new schedule will be used "
                    + "for tomorrow's Daily Quest.";
        }

        return "Complete today's Daily Quest "
                + "to change your workout window.";
    }

    // =====================================
    // SAVED WORKOUT WINDOW
    // =====================================

    public static int getStartTime(Context context) {

        return getValidWindow(context)[0];
    }

    public static int getEndTime(Context context) {

        return getValidWindow(context)[1];
    }

    private static int[] getValidWindow(Context context) {

        int start = prefs(context).getInt(
                KEY_START,
                DEFAULT_START
        );

        int end = prefs(context).getInt(
                KEY_END,
                DEFAULT_END
        );

        if (!isValidWindow(start, end)) {

            return new int[]{
                    DEFAULT_START,
                    DEFAULT_END
            };
        }

        return new int[]{start, end};
    }

    // =====================================
    // WORKOUT WINDOW VALIDATION
    // =====================================

    public static boolean isValidWindow(
            int startMinutes,
            int endMinutes) {

        if (startMinutes < 0
                || startMinutes >= 1440
                || endMinutes < 0
                || endMinutes >= 1440) {

            return false;
        }

        int duration = endMinutes - startMinutes;

        return duration > 0
                && duration <= MAX_WINDOW_MINUTES;
    }

    // =====================================
    // SAVE FIRST WORKOUT WINDOW
    // =====================================

    public static synchronized boolean saveInitialWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes,
            boolean remindersEnabled) {

        if (!isValidWindow(startMinutes, endMinutes)) {
            return false;
        }

        if (hasConfiguredWorkoutWindow(context)) {

            // Allow an identical retry if onboarding
            // was interrupted after saving the schedule.

            if (getStartTime(context) != startMinutes
                    || getEndTime(context) != endMinutes) {

                return false;
            }

            return prefs(context).edit()
                    .putBoolean(
                            KEY_REMINDERS,
                            remindersEnabled
                    )
                    .commit();
        }

        return prefs(context).edit()
                .putInt(KEY_START, startMinutes)
                .putInt(KEY_END, endMinutes)
                .putBoolean(KEY_REMINDERS, remindersEnabled)
                .putBoolean(KEY_SCHEDULE_CONFIGURED, true)
                .commit();
    }

    // =====================================
    // SAVE SCHEDULE FROM SETTINGS
    // =====================================

    public static synchronized boolean saveWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes) {

        if (!canEditWorkoutWindow(context)) {
            return false;
        }

        if (!isValidWindow(startMinutes, endMinutes)) {
            return false;
        }

        return prefs(context).edit()
                .putInt(KEY_START, startMinutes)
                .putInt(KEY_END, endMinutes)
                .putBoolean(KEY_SCHEDULE_CONFIGURED, true)
                .commit();
    }

    public static int getMaximumEndTime(
            int startMinutes) {

        return Math.min(
                startMinutes + MAX_WINDOW_MINUTES,
                1439
        );
    }

    // =====================================
    // REMINDER PREFERENCES
    // =====================================

    public static boolean areRemindersEnabled(
            Context context) {

        if (!hasConfiguredWorkoutWindow(context)) {
            return false;
        }

        return prefs(context).getBoolean(
                KEY_REMINDERS,
                true
        );
    }

    public static void setRemindersEnabled(
            Context context,
            boolean enabled) {

        prefs(context).edit()
                .putBoolean(KEY_REMINDERS, enabled)
                .apply();
    }

    // =====================================
    // COMPLETION TIME VALIDATION
    // =====================================

    public static boolean isWithinWorkoutWindow(
            Context context) {

        return isWithinWorkoutWindow(
                context,
                System.currentTimeMillis()
        );
    }

    public static boolean isWithinWorkoutWindow(
            Context context,
            long completionTimeMillis) {

        Calendar calendar = Calendar.getInstance();

        calendar.setTimeInMillis(completionTimeMillis);

        // Maintenance Mode retains its
        // all-day workout access.

        if (isMaintenanceMode(context)) {

            Calendar today = Calendar.getInstance();

            return calendar.get(Calendar.YEAR)
                    == today.get(Calendar.YEAR)

                    && calendar.get(Calendar.DAY_OF_YEAR)
                    == today.get(Calendar.DAY_OF_YEAR);
        }

        // Never award on-time XP based on
        // an unconfigured default schedule.

        if (!hasConfiguredWorkoutWindow(context)) {
            return false;
        }

        int minutes =
                calendar.get(Calendar.HOUR_OF_DAY) * 60
                        + calendar.get(Calendar.MINUTE);

        return minutes >= getStartTime(context)
                && minutes <= getEndTime(context);
    }

    // =====================================
    // XP REWARD
    // =====================================

    public static int getCompletionXp(
            Context context) {

        return isWithinWorkoutWindow(context)
                ? ON_TIME_XP
                : OUTSIDE_WINDOW_XP;
    }

    // =====================================
    // TIME FORMATTING
    // =====================================

    public static String formatTime(int totalMinutes) {

        if (totalMinutes < 0 || totalMinutes >= 1440) {
            return "Select time";
        }

        int hour = totalMinutes / 60;
        int minute = totalMinutes % 60;

        int displayHour = hour % 12;

        if (displayHour == 0) {
            displayHour = 12;
        }

        String period = hour < 12 ? "AM" : "PM";

        return String.format(
                Locale.getDefault(),
                "%d:%02d %s",
                displayHour,
                minute,
                period
        );
    }

    // =====================================
    // DURATION FORMATTING
    // =====================================

    public static String formatDuration(int minutes) {

        minutes = Math.max(0, minutes);

        int hours = minutes / 60;
        int remainingMinutes = minutes % 60;

        if (hours == 0) {

            return remainingMinutes + "m";
        }

        if (remainingMinutes == 0) {

            return hours + "h";
        }

        return hours + "h " + remainingMinutes + "m";
    }

    // =====================================
    // HOME SCREEN STATUS
    // =====================================

    public static String getHomeStatus(
            Context context) {

        if (DailyQuestProgress.isCompletedToday(context)) {

            return "Daily Quest completed today ✓";
        }

        if (isMaintenanceMode(context)) {

            return "Maintenance Mode · Resets in "
                    + DailyQuestProgress.getResetCountdown();
        }

        if (!hasConfiguredWorkoutWindow(context)) {

            return "Choose your workout window in Daily Goals.";
        }

        Calendar now = Calendar.getInstance();

        int currentMinutes =
                now.get(Calendar.HOUR_OF_DAY) * 60
                        + now.get(Calendar.MINUTE);

        int start = getStartTime(context);
        int end = getEndTime(context);

        if (currentMinutes < start) {

            return "Daily Quest starts at "
                    + formatTime(start)
                    + " (in "
                    + formatDuration(start - currentMinutes)
                    + ")";
        }

        if (currentMinutes <= end) {

            return "Full XP window: "
                    + formatDuration(
                    Math.max(0, end - currentMinutes)
            )
                    + " remaining";
        }

        return "Full XP window ended. "
                + "Complete today for 20 XP.";
    }
}