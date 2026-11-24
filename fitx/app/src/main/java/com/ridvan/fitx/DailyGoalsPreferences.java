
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

    // Default workout schedule: 6 AM - 9 AM.

    public static final int DEFAULT_START = 6 * 60;

    public static final int DEFAULT_END = 9 * 60;

    public static final int MAX_WINDOW_MINUTES = 300;

    public static final int PRE_START_MINUTES = 15;

    public static final int DEADLINE_REMINDER_MINUTES = 60;

    // Daily Quest XP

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
    // WORKOUT WINDOW EDIT RESTRICTION
    // =====================================

    public static boolean canEditWorkoutWindow(
            Context context) {

        return DailyQuestProgress.isCompletedToday(
                context
        );
    }

    public static String getWorkoutWindowEditHint(
            Context context) {

        if (canEditWorkoutWindow(context)) {

            return "You can now change your workout window. "
                    + "Your new schedule will be used "
                    + "for tomorrow's Daily Quest.";
        }

        return "Complete today's Daily Quest "
                + "to change your workout window.";
    }

    // =====================================
    // WORKOUT TIME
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

    public static boolean isValidWindow(
            int startMinutes,
            int endMinutes) {

        if (startMinutes < 0 ||
                startMinutes >= 1440) {

            return false;
        }

        if (endMinutes < 0 ||
                endMinutes >= 1440) {

            return false;
        }

        int duration = endMinutes - startMinutes;

        return duration > 0
                && duration <= MAX_WINDOW_MINUTES;
    }

    // =====================================
    // SAVE WORKOUT WINDOW
    // =====================================

    public static boolean saveWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes) {

        // Prevent users from changing today's
        // workout window before completing the quest.

        if (!canEditWorkoutWindow(context)) {

            return false;
        }

        // Validate the selected workout window.

        if (!isValidWindow(
                startMinutes,
                endMinutes
        )) {

            return false;
        }

        prefs(context)
                .edit()
                .putInt(KEY_START, startMinutes)
                .putInt(KEY_END, endMinutes)
                .apply();

        return true;
    }

    public static int getMaximumEndTime(
            int startMinutes) {

        return Math.min(
                startMinutes + MAX_WINDOW_MINUTES,
                1439
        );
    }

    // =====================================
    // REMINDERS
    // =====================================

    public static boolean areRemindersEnabled(
            Context context) {

        return prefs(context).getBoolean(
                KEY_REMINDERS,
                true
        );
    }

    public static void setRemindersEnabled(
            Context context,
            boolean enabled) {

        prefs(context)
                .edit()
                .putBoolean(KEY_REMINDERS, enabled)
                .apply();
    }

    // =====================================
    // COMPLETION TIME AND XP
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

        calendar.setTimeInMillis(
                completionTimeMillis
        );

        int minutes =
                calendar.get(Calendar.HOUR_OF_DAY) * 60
                        + calendar.get(Calendar.MINUTE);

        return minutes >= getStartTime(context)
                && minutes <= getEndTime(context);
    }

    public static int getCompletionXp(
            Context context) {

        return isWithinWorkoutWindow(context)
                ? ON_TIME_XP
                : OUTSIDE_WINDOW_XP;
    }

    // =====================================
    // TIME DISPLAY
    // =====================================

    public static String formatTime(
            int totalMinutes) {

        int hour = totalMinutes / 60;

        int minute = totalMinutes % 60;

        int displayHour = hour % 12;

        if (displayHour == 0) {

            displayHour = 12;
        }

        String period = hour < 12
                ? "AM"
                : "PM";

        return String.format(
                Locale.getDefault(),
                "%d:%02d %s",
                displayHour,
                minute,
                period
        );
    }

    public static String formatDuration(
            int minutes) {

        int hours = minutes / 60;

        int remainingMinutes = minutes % 60;

        if (hours == 0) {

            return remainingMinutes + "m";
        }

        if (remainingMinutes == 0) {

            return hours + "h";
        }

        return hours + "h "
                + remainingMinutes + "m";
    }

    // =====================================
    // HOME SCREEN STATUS
    // =====================================

    public static String getHomeStatus(
            Context context) {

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
                    + formatDuration(
                    start - currentMinutes
            )
                    + ")";
        }

        if (currentMinutes <= end) {

            return "Full XP window: "
                    + formatDuration(
                    Math.max(
                            0,
                            end - currentMinutes
                    )
            )
                    + " remaining";
        }

        return "Full XP window ended. "
                + "Complete today for 20 XP.";
    }
}
