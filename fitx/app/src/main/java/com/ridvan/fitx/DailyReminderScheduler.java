package com.ridvan.fitx;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationManagerCompat;

import java.util.Calendar;

public final class DailyReminderScheduler {

    public static final String ACTION_REMINDER =
            "com.ridvan.fitx.DAILY_REMINDER";

    public static final String EXTRA_TYPE =
            "reminder_type";

    public static final String EXTRA_QUEST_DAY =
            "quest_day_millis";

    public static final int TYPE_PREPARE = 1;
    public static final int TYPE_START = 2;
    public static final int TYPE_DEADLINE = 3;

    private DailyReminderScheduler() {
    }

    // =====================================
    // REFRESH ALL REMINDERS
    // =====================================

    public static void refresh(Context context) {

        Context app = context.getApplicationContext();

        cancelScheduled(app);

        if (!DailyGoalsPreferences.areRemindersEnabled(app)) {
            return;
        }

        scheduleNext(app, TYPE_PREPARE);
        scheduleNext(app, TYPE_START);
        scheduleNext(app, TYPE_DEADLINE);
    }

    // =====================================
    // SCHEDULE THE NEXT OCCURRENCE
    // =====================================

    public static void scheduleNext(
            Context context,
            int type) {

        if (!DailyGoalsPreferences.areRemindersEnabled(
                context)) {
            return;
        }

        int start = DailyGoalsPreferences.getStartTime(
                context
        );

        int end = DailyGoalsPreferences.getEndTime(
                context
        );

        // Do not send an hour-before-end reminder
        // for a window of one hour or less.

        if (type == TYPE_DEADLINE &&
                end - start <= 60) {
            return;
        }

        AlarmManager manager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        if (manager == null) {
            return;
        }

        Calendar today = Calendar.getInstance();

        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);

        long now = System.currentTimeMillis();

        // Look for the next uncompleted quest day.

        for (int offset = 0; offset < 4; offset++) {

            Calendar questDay =
                    (Calendar) today.clone();

            questDay.add(
                    Calendar.DAY_OF_YEAR,
                    offset
            );

            long triggerAt =
                    getTriggerTime(context, questDay, type);

            if (triggerAt <= now) {
                continue;
            }

            if (DailyQuestProgress.isCompletedOn(
                    context,
                    questDay
            )) {
                continue;
            }

            Intent intent = new Intent(
                    context,
                    DailyReminderReceiver.class
            );

            intent.setAction(ACTION_REMINDER);

            intent.putExtra(EXTRA_TYPE, type);

            intent.putExtra(
                    EXTRA_QUEST_DAY,
                    questDay.getTimeInMillis()
            );

            PendingIntent pendingIntent =
                    PendingIntent.getBroadcast(
                            context,
                            4000 + type,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT
                                    | PendingIntent.FLAG_IMMUTABLE
                    );

            // Inexact alarm: no special exact-alarm
            // permission is needed.

            manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
            );

            return;
        }
    }

    // =====================================
    // CALCULATE TRIGGER TIME
    // =====================================

    public static long getTriggerTime(
            Context context,
            Calendar questDay,
            int type) {

        int start = DailyGoalsPreferences.getStartTime(
                context
        );

        int end = DailyGoalsPreferences.getEndTime(
                context
        );

        Calendar trigger =
                (Calendar) questDay.clone();

        trigger.set(Calendar.HOUR_OF_DAY, 0);
        trigger.set(Calendar.MINUTE, 0);
        trigger.set(Calendar.SECOND, 0);
        trigger.set(Calendar.MILLISECOND, 0);

        if (type == TYPE_PREPARE) {

            trigger.add(
                    Calendar.MINUTE,
                    start - DailyGoalsPreferences
                            .PRE_START_MINUTES
            );

        } else if (type == TYPE_START) {

            trigger.add(Calendar.MINUTE, start);

        } else if (type == TYPE_DEADLINE) {

            trigger.add(
                    Calendar.MINUTE,
                    end - DailyGoalsPreferences
                            .DEADLINE_REMINDER_MINUTES
            );
        }

        return trigger.getTimeInMillis();
    }

    // =====================================
    // GET WORKOUT START / END TIMESTAMP
    // =====================================

    public static long getQuestTime(
            Context context,
            Calendar questDay,
            boolean isStart) {

        Calendar time =
                (Calendar) questDay.clone();

        time.set(Calendar.HOUR_OF_DAY, 0);
        time.set(Calendar.MINUTE, 0);
        time.set(Calendar.SECOND, 0);
        time.set(Calendar.MILLISECOND, 0);

        time.add(
                Calendar.MINUTE,
                isStart
                        ? DailyGoalsPreferences
                          .getStartTime(context)
                        : DailyGoalsPreferences
                          .getEndTime(context)
        );

        return time.getTimeInMillis();
    }

    // =====================================
    // CANCEL SCHEDULED REMINDERS
    // =====================================

    public static void cancelScheduled(
            Context context) {

        AlarmManager manager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        if (manager == null) {
            return;
        }

        for (int type = TYPE_PREPARE;
             type <= TYPE_DEADLINE;
             type++) {

            Intent intent = new Intent(
                    context,
                    DailyReminderReceiver.class
            );

            intent.setAction(ACTION_REMINDER);

            PendingIntent pendingIntent =
                    PendingIntent.getBroadcast(
                            context,
                            4000 + type,
                            intent,
                            PendingIntent.FLAG_NO_CREATE
                                    | PendingIntent.FLAG_IMMUTABLE
                    );

            if (pendingIntent != null) {

                manager.cancel(pendingIntent);
                pendingIntent.cancel();
            }
        }
    }

    // =====================================
    // CALLED AFTER QUEST COMPLETION
    // =====================================

    public static void onDailyQuestCompleted(
            Context context) {

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(context);

        notifications.cancel(4001);
        notifications.cancel(4002);
        notifications.cancel(4003);

        // Move future reminders to the next
        // uncompleted Daily Quest day.

        refresh(context);
    }
}
