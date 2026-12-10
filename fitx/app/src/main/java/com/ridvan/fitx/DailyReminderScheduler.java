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

    // =====================================
    // REMINDER CONFIGURATION
    // =====================================

    public static final String ACTION_REMINDER =
            "com.ridvan.fitx.DAILY_REMINDER";

    public static final String EXTRA_TYPE =
            "reminder_type";

    public static final String EXTRA_QUEST_DAY =
            "quest_day_millis";

    public static final String EXTRA_USER_UID =
            "reminder_user_uid";

    public static final String EXTRA_TRIGGER_TIME =
            "reminder_trigger_time";

    public static final String EXTRA_WINDOW_START =
            "reminder_window_start";

    public static final String EXTRA_WINDOW_END =
            "reminder_window_end";

    public static final String EXTRA_MAINTENANCE =
            "reminder_maintenance";

    public static final int TYPE_PREPARE = 1;
    public static final int TYPE_START = 2;
    public static final int TYPE_DEADLINE = 3;

    private static final int REQUEST_BASE = 4000;

    private static final int MAX_SEARCH_DAYS = 14;

    private DailyReminderScheduler() {
    }

    // =====================================
    // ACCOUNT VALIDATION
    // =====================================

    private static boolean hasVerifiedUser(
            Context context) {

        return AccountDeletionState
                .isCurrentAccountActive(context);
    }

    private static boolean canSchedule(
            Context context,
            String uid) {

        return AccountDeletionState.isAccountActive(
                context,
                uid
        )

                && TimeSecurityManager.canEarnRewards(
                context
        )

                && OnboardingPreferences.isCompleted(
                context
        )

                && DailyGoalsPreferences
                .areRemindersEnabled(context);
    }

    // =====================================
    // MAINTENANCE MODE
    // =====================================

    public static boolean isMaintenance(
            Context context) {

        // Use the current locked plan rather than
        // immediately switching at Level 50.

        return WorkoutPlanManager
                .isMaintenanceToday(context);
    }

    // =====================================
    // REFRESH ALL REMINDERS
    // =====================================

    public static void refresh(Context context) {

        Context app =
                context.getApplicationContext();

        cancelScheduled(app);

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null
                || !user.isEmailVerified()) {

            return;
        }

        String uid = user.getUid();

        if (!canSchedule(app, uid)) {

            return;
        }

        try {

            // Evaluate the current plan only
            // after validating the device clock.

            WorkoutPlanManager.getDailyPlan(app);

            if (!canSchedule(app, uid)) {

                return;
            }

            // Each reminder independently finds
            // its next eligible workout cycle.
            //
            // Maintenance cycles automatically
            // reject preparation and deadline
            // reminders.

            scheduleNext(app, TYPE_PREPARE);

            scheduleNext(app, TYPE_START);

            scheduleNext(app, TYPE_DEADLINE);

        } catch (RuntimeException exception) {

            android.util.Log.e(

                    "FitXReminders",

                    "Unable to refresh workout reminders",

                    exception
            );

            cancelScheduled(app);
        }
    }

    // =====================================
    // CALENDAR HELPERS
    // =====================================

    private static Calendar startOfDay(
            Calendar date) {

        Calendar day =
                (Calendar) date.clone();

        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);

        return day;
    }

    private static Calendar atMinutes(
            Calendar date,
            int minutes) {

        Calendar time =
                startOfDay(date);

        time.set(
                Calendar.HOUR_OF_DAY,
                minutes / 60
        );

        time.set(
                Calendar.MINUTE,
                minutes % 60
        );

        return time;
    }

    // =====================================
    // REMINDER WORKOUT WINDOW
    // =====================================

    private static final class ReminderWindow {

        final boolean maintenance;

        final int startMinutes;
        final int endMinutes;

        final long startMillis;
        final long endMillis;

        ReminderWindow(
                boolean maintenance,
                int startMinutes,
                int endMinutes,
                long startMillis,
                long endMillis) {

            this.maintenance = maintenance;

            this.startMinutes = startMinutes;

            this.endMinutes = endMinutes;

            this.startMillis = startMillis;

            this.endMillis = endMillis;
        }
    }

    // =====================================
    // RESOLVE WORKOUT MODE FOR A QUEST DATE
    // =====================================

    private static boolean isMaintenanceForDay(
            Context context,
            Calendar questDay) {

        WorkoutPlanManager.DailyPlan currentPlan =
                WorkoutPlanManager.getDailyPlan(
                        context
                );

        String requestedKey =
                QuestCycleManager.getDateKey(
                        questDay
                );

        if (requestedKey.equals(
                currentPlan.dateKey
        )) {

            return currentPlan.maintenance;
        }

        // If Level 50 was unlocked during the
        // current regular quest, subsequent
        // cycles will enter Maintenance Mode.

        if (requestedKey.compareTo(
                currentPlan.dateKey
        ) > 0) {

            return WorkoutPlanManager
                    .isMaintenanceUnlocked(
                            context
                    );
        }

        return currentPlan.maintenance;
    }

    // =====================================
    // RESOLVE ACTIVE OR PENDING SCHEDULE
    // =====================================

    private static ReminderWindow resolveWindow(
            Context context,
            Calendar questDay) {

        boolean maintenance =
                isMaintenanceForDay(
                        context,
                        questDay
                );

        int start =
                DailyGoalsPreferences.getStartTime(
                        context
                );

        int end =
                DailyGoalsPreferences.getEndTime(
                        context
                );

        // =====================================
        // MAINTENANCE MODE
        // =====================================

        if (maintenance) {

            Calendar dayStart =
                    startOfDay(questDay);

            Calendar dayEnd =
                    (Calendar) dayStart.clone();

            dayEnd.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );

            return new ReminderWindow(

                    true,

                    start,

                    end,

                    dayStart.getTimeInMillis(),

                    dayEnd.getTimeInMillis()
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

            if (effectiveTime > 0L) {

                Calendar effectiveDay =
                        Calendar.getInstance();

                effectiveDay.setTimeInMillis(
                        effectiveTime
                );

                String effectiveKey =
                        QuestCycleManager.getDateKey(
                                effectiveDay
                        );

                String requestedKey =
                        QuestCycleManager.getDateKey(
                                questDay
                        );

                int comparison =
                        requestedKey.compareTo(
                                effectiveKey
                        );

                if (comparison >= 0) {

                    int pendingStart =
                            DailyGoalsPreferences
                                    .getPendingStartTime(
                                            context
                                    );

                    int pendingEnd =
                            DailyGoalsPreferences
                                    .getPendingEndTime(
                                            context
                                    );

                    if (DailyGoalsPreferences
                            .isValidWindow(
                                    pendingStart,
                                    pendingEnd
                            )) {

                        start = pendingStart;

                        end = pendingEnd;
                    }

                } else {

                    // The existing quest remains
                    // active until the pending
                    // schedule becomes effective.
                    //
                    // Do not schedule an additional
                    // regular quest between cycles.

                    String currentKey =
                            WorkoutPlanManager
                                    .getCurrentQuestKey(
                                            context
                                    );

                    if (requestedKey.compareTo(
                            currentKey
                    ) > 0) {

                        return null;
                    }
                }
            }
        }

        // =====================================
        // VALIDATE WORKOUT WINDOW
        // =====================================

        if (!DailyGoalsPreferences.isValidWindow(
                start,
                end
        )) {

            return null;
        }

        Calendar windowStart =
                atMinutes(
                        questDay,
                        start
                );

        Calendar windowEnd =
                atMinutes(
                        questDay,
                        end
                );

        long startMillis =
                windowStart.getTimeInMillis();

        long endMillis =
                windowEnd.getTimeInMillis();

        if (endMillis <= startMillis) {

            return null;
        }

        return new ReminderWindow(

                false,

                start,

                end,

                startMillis,

                endMillis
        );
    }

    // =====================================
    // CALCULATE REMINDER TRIGGER
    // =====================================

    private static long calculateTrigger(
            Calendar questDay,
            ReminderWindow window,
            int type) {

        if (window == null) {

            return -1L;
        }

        if (type < TYPE_PREPARE

                || type > TYPE_DEADLINE) {

            return -1L;
        }

        // Maintenance uses one reminder at
        // the user's preferred start time.

        if (window.maintenance) {

            if (type != TYPE_START) {

                return -1L;
            }

            return atMinutes(

                    questDay,

                    window.startMinutes

            ).getTimeInMillis();
        }

        // Preparation reminder.

        if (type == TYPE_PREPARE) {

            return window.startMillis

                    - DailyGoalsPreferences
                    .PRE_START_MINUTES * 60_000L;
        }

        // Workout window opening reminder.

        if (type == TYPE_START) {

            return window.startMillis;
        }

        // Deadline reminders are unnecessary
        // for workout windows of one hour or less.

        int duration =
                window.endMinutes

                        - window.startMinutes;

        if (duration <=

                DailyGoalsPreferences
                        .DEADLINE_REMINDER_MINUTES) {

            return -1L;
        }

        long deadline =
                window.endMillis

                        - DailyGoalsPreferences
                        .DEADLINE_REMINDER_MINUTES
                        * 60_000L;

        if (deadline <= window.startMillis) {

            return -1L;
        }

        return deadline;
    }

    // =====================================
    // SCHEDULE NEXT REMINDER OCCURRENCE
    // =====================================

    public static void scheduleNext(
            Context context,
            int type) {

        if (type < TYPE_PREPARE

                || type > TYPE_DEADLINE) {

            return;
        }

        Context app =
                context.getApplicationContext();

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null

                || !user.isEmailVerified()) {

            return;
        }

        final String reminderOwnerUid =
                user.getUid();

        if (!canSchedule(
                app,
                reminderOwnerUid
        )) {

            return;
        }

        AlarmManager manager =
                (AlarmManager) app.getSystemService(
                        Context.ALARM_SERVICE
                );

        if (manager == null) {

            return;
        }

        try {

            // Safely activate a pending schedule
            // when its effective time is reached.

            WorkoutPlanManager.getDailyPlan(app);

            if (!canSchedule(
                    app,
                    reminderOwnerUid
            )) {

                return;
            }

            Calendar today =
                    startOfDay(
                            Calendar.getInstance()
                    );

            long now =
                    System.currentTimeMillis();

            String lastCompletedKey =
                    DailyQuestProgress
                            .getLastCompletedCycleKey(
                                    app
                            );

            // Find the next valid reminder,
            // including preparation reminders
            // for tomorrow's early workout.

            for (int offset = 0;
                 offset < MAX_SEARCH_DAYS;
                 offset++) {

                Calendar questDay =
                        (Calendar) today.clone();

                questDay.add(
                        Calendar.DAY_OF_YEAR,
                        offset
                );

                String questKey =
                        QuestCycleManager.getDateKey(
                                questDay
                        );

                // Never schedule a reminder for
                // a completed or previously
                // passed rewarded quest.

                if (!lastCompletedKey.isEmpty()

                        && questKey.compareTo(
                        lastCompletedKey
                ) <= 0) {

                    continue;
                }

                if (DailyQuestProgress.isCompletedOn(

                        app,

                        questDay
                )) {

                    continue;
                }

                ReminderWindow window =
                        resolveWindow(
                                app,
                                questDay
                        );

                if (window == null) {

                    continue;
                }

                long triggerAt =
                        calculateTrigger(

                                questDay,

                                window,

                                type
                        );

                if (triggerAt <= now) {

                    continue;
                }

                // =====================================
                // BUILD ACCOUNT-SPECIFIC REMINDER
                // =====================================

                Intent intent =
                        new Intent(

                                app,

                                DailyReminderReceiver.class
                        );

                intent.setAction(
                        ACTION_REMINDER
                );

                intent.putExtra(
                        EXTRA_TYPE,
                        type
                );

                intent.putExtra(

                        EXTRA_USER_UID,

                        reminderOwnerUid
                );

                intent.putExtra(

                        EXTRA_QUEST_DAY,

                        questDay.getTimeInMillis()
                );

                intent.putExtra(

                        EXTRA_TRIGGER_TIME,

                        triggerAt
                );

                intent.putExtra(

                        EXTRA_WINDOW_START,

                        window.startMillis
                );

                intent.putExtra(

                        EXTRA_WINDOW_END,

                        window.endMillis
                );

                intent.putExtra(

                        EXTRA_MAINTENANCE,

                        window.maintenance
                );

                // =====================================
                // FINAL SECURITY VALIDATION
                // =====================================

                if (!canSchedule(

                        app,

                        reminderOwnerUid
                )) {

                    return;
                }

                if (triggerAt <=
                        System.currentTimeMillis()) {

                    continue;
                }

                PendingIntent pendingIntent =
                        PendingIntent.getBroadcast(

                                app,

                                REQUEST_BASE + type,

                                intent,

                                PendingIntent.FLAG_UPDATE_CURRENT

                                        | PendingIntent.FLAG_IMMUTABLE
                        );

                if (!AccountDeletionState.isAccountActive(

                        app,

                        reminderOwnerUid
                )) {

                    pendingIntent.cancel();

                    return;
                }

                // Preserve the existing inexact
                // alarm implementation.
                //
                // No additional exact alarm
                // permission is required.

                manager.setAndAllowWhileIdle(

                        AlarmManager.RTC_WAKEUP,

                        triggerAt,

                        pendingIntent
                );

                return;
            }

            // No eligible reminder was found.

            cancelReminder(app, type);

        } catch (RuntimeException exception) {

            android.util.Log.e(

                    "FitXReminders",

                    "Unable to schedule reminder type "
                            + type,

                    exception
            );

            cancelReminder(app, type);
        }
    }

    // =====================================
    // PUBLIC REMINDER TIME CALCULATION
    // =====================================

    public static long getTriggerTime(
            Context context,
            Calendar questDay,
            int type) {

        if (questDay == null

                || !hasVerifiedUser(context)

                || !TimeSecurityManager
                .canEarnRewards(context)) {

            return -1L;
        }

        try {

            ReminderWindow window =
                    resolveWindow(

                            context,

                            questDay
                    );

            return calculateTrigger(

                    questDay,

                    window,

                    type
            );

        } catch (RuntimeException exception) {

            return -1L;
        }
    }

    // =====================================
    // PUBLIC WORKOUT WINDOW TIMESTAMPS
    // =====================================

    public static long getQuestTime(
            Context context,
            Calendar questDay,
            boolean isStart) {

        if (questDay == null

                || !hasVerifiedUser(context)

                || !TimeSecurityManager
                .canEarnRewards(context)) {

            return -1L;
        }

        try {

            ReminderWindow window =
                    resolveWindow(

                            context,

                            questDay
                    );

            if (window == null) {

                return -1L;
            }

            return isStart

                    ? window.startMillis

                    : window.endMillis;

        } catch (RuntimeException exception) {

            return -1L;
        }
    }

    // =====================================
    // CHECK REMINDER SCHEDULE CONSISTENCY
    // =====================================

    public static boolean isCurrentReminder(
            Context context,
            Intent intent) {

        if (intent == null

                || !ACTION_REMINDER.equals(
                intent.getAction()
        )) {

            return false;
        }

        String uid =
                intent.getStringExtra(
                        EXTRA_USER_UID
                );

        if (!canSchedule(
                context,
                uid
        )) {

            return false;
        }

        int type =
                intent.getIntExtra(
                        EXTRA_TYPE,
                        -1
                );

        long questDayMillis =
                intent.getLongExtra(
                        EXTRA_QUEST_DAY,
                        -1L
                );

        long savedTrigger =
                intent.getLongExtra(
                        EXTRA_TRIGGER_TIME,
                        -1L
                );

        long savedWindowStart =
                intent.getLongExtra(
                        EXTRA_WINDOW_START,
                        -1L
                );

        long savedWindowEnd =
                intent.getLongExtra(
                        EXTRA_WINDOW_END,
                        -1L
                );

        boolean savedMaintenance =
                intent.getBooleanExtra(
                        EXTRA_MAINTENANCE,
                        false
                );

        if (type < TYPE_PREPARE

                || type > TYPE_DEADLINE

                || questDayMillis <= 0L

                || savedTrigger <= 0L

                || savedWindowStart <= 0L

                || savedWindowEnd <= savedWindowStart) {

            return false;
        }

        try {

            Calendar questDay =
                    Calendar.getInstance();

            questDay.setTimeInMillis(
                    questDayMillis
            );

            if (DailyQuestProgress.isCompletedOn(

                    context,

                    questDay
            )) {

                return false;
            }

            String questKey =
                    QuestCycleManager.getDateKey(
                            questDay
                    );

            String lastCompleted =
                    DailyQuestProgress
                            .getLastCompletedCycleKey(
                                    context
                            );

            if (!lastCompleted.isEmpty()

                    && questKey.compareTo(
                    lastCompleted
            ) <= 0) {

                return false;
            }

            ReminderWindow currentWindow =
                    resolveWindow(

                            context,

                            questDay
                    );

            if (currentWindow == null) {

                return false;
            }

            long currentTrigger =
                    calculateTrigger(

                            questDay,

                            currentWindow,

                            type
                    );

            // Reject old reminders if the user
            // changed their schedule or workout
            // mode after the alarm was created.

            if (savedMaintenance !=
                    currentWindow.maintenance) {

                return false;
            }

            if (savedWindowStart !=
                    currentWindow.startMillis) {

                return false;
            }

            if (savedWindowEnd !=
                    currentWindow.endMillis) {

                return false;
            }

            if (savedTrigger != currentTrigger) {

                return false;
            }

            long now =
                    System.currentTimeMillis();

            // Do not deliver a reminder before
            // its trigger or after the window.

            if (now < savedTrigger

                    || now >= savedWindowEnd) {

                return false;
            }

            if (type == TYPE_PREPARE

                    && now >= savedWindowStart) {

                return false;
            }

            return canSchedule(
                    context,
                    uid
            );

        } catch (RuntimeException exception) {

            return false;
        }
    }

    // =====================================
    // CANCEL A SINGLE REMINDER
    // =====================================

    private static void cancelReminder(
            Context context,
            int type) {

        AlarmManager manager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        Intent intent =
                new Intent(

                        context,

                        DailyReminderReceiver.class
                );

        intent.setAction(
                ACTION_REMINDER
        );

        PendingIntent pendingIntent =
                PendingIntent.getBroadcast(

                        context,

                        REQUEST_BASE + type,

                        intent,

                        PendingIntent.FLAG_NO_CREATE

                                | PendingIntent.FLAG_IMMUTABLE
                );

        if (pendingIntent != null) {

            if (manager != null) {

                manager.cancel(
                        pendingIntent
                );
            }

            pendingIntent.cancel();
        }
    }

    // =====================================
    // CANCEL ALL SCHEDULED REMINDERS
    // =====================================

    public static void cancelScheduled(
            Context context) {

        Context app =
                context.getApplicationContext();

        for (int type = TYPE_PREPARE;

             type <= TYPE_DEADLINE;

             type++) {

            cancelReminder(
                    app,
                    type
            );
        }
    }

    // =====================================
    // CLEAR VISIBLE WORKOUT NOTIFICATIONS
    // =====================================

    private static void clearNotifications(
            Context context) {

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(
                        context
                );

        notifications.cancel(
                REQUEST_BASE + TYPE_PREPARE
        );

        notifications.cancel(
                REQUEST_BASE + TYPE_START
        );

        notifications.cancel(
                REQUEST_BASE + TYPE_DEADLINE
        );
    }

    // =====================================
    // ACCOUNT LOGOUT OR DELETION
    // =====================================

    public static void onUserLogout(
            Context context) {

        cancelScheduled(context);

        clearNotifications(context);
    }

    // =====================================
    // DEVICE TIME RESTRICTION
    // =====================================

    public static void onTimeRestricted(
            Context context) {

        cancelScheduled(context);

        clearNotifications(context);
    }

    // =====================================
    // DAILY QUEST COMPLETION
    // =====================================

    public static void onDailyQuestCompleted(
            Context context) {

        if (!hasVerifiedUser(context)) {

            return;
        }

        clearNotifications(context);

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            cancelScheduled(context);

            return;
        }

        // Find the next incomplete quest,
        // respecting any pending schedule.

        refresh(context);
    }
}