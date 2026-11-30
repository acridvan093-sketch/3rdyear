package com.ridvan.fitx;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationManagerCompat;

import java.util.Calendar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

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
    public static final String EXTRA_USER_UID =
            "reminder_user_uid";
    private static boolean hasVerifiedUser() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified();
    }

    private DailyReminderScheduler() {
    }

    // =====================================
    // MAINTENANCE MODE
    // =====================================

    public static boolean isMaintenance(
            Context context) {

        return WorkoutPlanManager
                .isMaintenanceUnlocked(context);
    }

    // =====================================
    // REFRESH REMINDERS
    // =====================================

    public static void refresh(Context context) {

        Context app =
                context.getApplicationContext();

        // Cancel previously scheduled reminders.

        cancelScheduled(app);

        // Do not schedule reminders while logged out.

        if (!hasVerifiedUser()) {

            return;
        }

        if (!OnboardingPreferences.isCompleted(app)) {

            return;
        }

        if (!DailyGoalsPreferences
                .areRemindersEnabled(app)) {

            return;
        }

        if (isMaintenance(app)) {

            // Maintenance users receive
            // only one optional reminder.

            scheduleNext(app, TYPE_START);

        } else {

            scheduleNext(app, TYPE_PREPARE);

            scheduleNext(app, TYPE_START);

            scheduleNext(app, TYPE_DEADLINE);
        }
    }

    // =====================================
    // SCHEDULE NEXT OCCURRENCE
    // =====================================

    public static void scheduleNext(
            Context context,
            int type) {
        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            return;
        }

        final String reminderOwnerUid = user.getUid();

        if (!DailyGoalsPreferences
                .areRemindersEnabled(context)) {

            return;
        }

        if (type < TYPE_PREPARE ||
                type > TYPE_DEADLINE) {

            return;
        }

        boolean maintenance =
                isMaintenance(context);

        if (maintenance &&
                type != TYPE_START) {

            return;
        }

        int start =
                DailyGoalsPreferences
                        .getStartTime(context);

        int end =
                DailyGoalsPreferences
                        .getEndTime(context);

        if (!maintenance &&
                type == TYPE_DEADLINE &&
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

        // Find the next valid, incomplete quest.

        for (int offset = 0; offset < 4; offset++) {

            Calendar questDay =
                    (Calendar) today.clone();

            questDay.add(
                    Calendar.DAY_OF_YEAR,
                    offset
            );

            long triggerAt =
                    getTriggerTime(
                            context,
                            questDay,
                            type
                    );

            if (triggerAt <= now) {

                continue;
            }

            if (DailyQuestProgress.isCompletedOn(
                    context,
                    questDay)) {

                continue;
            }

            Intent intent =
                    new Intent(
                            context,
                            DailyReminderReceiver.class
                    );

            intent.setAction(ACTION_REMINDER);

            intent.putExtra(EXTRA_TYPE, type);
            intent.putExtra(
                    EXTRA_USER_UID,
                    reminderOwnerUid
            );

            intent.putExtra(
                    EXTRA_QUEST_DAY,
                    questDay.getTimeInMillis()
            );
            FirebaseUser currentUser =
                    FirebaseAuth.getInstance().getCurrentUser();

            if (currentUser == null
                    || !reminderOwnerUid.equals(
                    currentUser.getUid())) {

                return;
            }

            PendingIntent pendingIntent =
                    PendingIntent.getBroadcast(

                            context,

                            4000 + type,

                            intent,

                            PendingIntent.FLAG_UPDATE_CURRENT
                                    | PendingIntent.FLAG_IMMUTABLE
                    );

            manager.setAndAllowWhileIdle(

                    AlarmManager.RTC_WAKEUP,

                    triggerAt,

                    pendingIntent
            );

            return;
        }
    }
    // =====================================
// CANCEL REMINDERS DURING LOGOUT
// =====================================

    public static void onUserLogout(Context context) {

        cancelScheduled(context);

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(context);

        notifications.cancel(4001);

        notifications.cancel(4002);

        notifications.cancel(4003);
    }

    // =====================================
    // CALCULATE REMINDER TIME
    // =====================================

    public static long getTriggerTime(
            Context context,
            Calendar questDay,
            int type) {

        Calendar trigger =
                (Calendar) questDay.clone();

        trigger.set(Calendar.HOUR_OF_DAY, 0);
        trigger.set(Calendar.MINUTE, 0);
        trigger.set(Calendar.SECOND, 0);
        trigger.set(Calendar.MILLISECOND, 0);

        int start =
                DailyGoalsPreferences
                        .getStartTime(context);

        int end =
                DailyGoalsPreferences
                        .getEndTime(context);

        if (isMaintenance(context)) {

            if (type == TYPE_START) {

                trigger.add(
                        Calendar.MINUTE,
                        start
                );
            }

            return trigger.getTimeInMillis();
        }

        if (type == TYPE_PREPARE) {

            trigger.add(

                    Calendar.MINUTE,

                    start -
                            DailyGoalsPreferences
                                    .PRE_START_MINUTES
            );

        } else if (type == TYPE_START) {

            trigger.add(
                    Calendar.MINUTE,
                    start
            );

        } else if (type == TYPE_DEADLINE) {

            trigger.add(

                    Calendar.MINUTE,

                    end -
                            DailyGoalsPreferences
                                    .DEADLINE_REMINDER_MINUTES
            );
        }

        return trigger.getTimeInMillis();
    }

    // =====================================
    // WORKOUT WINDOW TIMESTAMPS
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

        if (isMaintenance(context)) {

            // Maintenance remains available
            // from midnight until next midnight.

            if (!isStart) {

                time.add(
                        Calendar.DAY_OF_YEAR,
                        1
                );
            }

            return time.getTimeInMillis();
        }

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
    // CANCEL EXISTING REMINDERS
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

            Intent intent =
                    new Intent(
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
    // AFTER QUEST COMPLETION
    // =====================================

    public static void onDailyQuestCompleted(
            Context context) {
        if (!hasVerifiedUser()) {

            return;
        }

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(context);

        notifications.cancel(4001);
        notifications.cancel(4002);
        notifications.cancel(4003);

        refresh(context);
    }
}