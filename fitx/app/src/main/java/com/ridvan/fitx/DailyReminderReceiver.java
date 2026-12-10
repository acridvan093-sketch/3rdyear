package com.ridvan.fitx;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

public class DailyReminderReceiver
        extends BroadcastReceiver {

    private static final String TAG =
            "FitXReminderReceiver";

    private static final String CHANNEL_ID =
            "fitx_daily_quest_reminders";

    private static final String CHANNEL_NAME =
            "Daily Quest Reminders";

    private static final int NOTIFICATION_BASE =
            4000;

    private static final long START_REMINDER_GRACE =
            30 * 60_000L;

    // =====================================
    // RECEIVE SYSTEM OR WORKOUT REMINDERS
    // =====================================

    @Override
    public void onReceive(
            Context context,
            Intent intent) {

        if (intent == null) {

            return;
        }

        Context app =
                context.getApplicationContext();

        String action =
                intent.getAction();

        if (action == null) {

            return;
        }

        // =====================================
        // RESTORE REMINDERS AFTER SYSTEM CHANGES
        // =====================================

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)

                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)

                || Intent.ACTION_TIME_CHANGED.equals(action)

                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {

            handleSystemChange(app);

            return;
        }

        if (!DailyReminderScheduler.ACTION_REMINDER
                .equals(action)) {

            return;
        }

        try {

            handleWorkoutReminder(
                    app,
                    intent
            );

        } catch (RuntimeException exception) {

            Log.e(

                    TAG,

                    "Unable to process workout reminder",

                    exception
            );
        }
    }

    // =====================================
    // HANDLE SYSTEM TIME OR BOOT CHANGES
    // =====================================

    private void handleSystemChange(
            Context context) {

        if (!AccountDeletionState
                .isCurrentAccountActive(context)) {

            DailyReminderScheduler
                    .onUserLogout(context);

            return;
        }

        try {

            TimeSecurityManager.Status status =
                    TimeSecurityManager.validateTime(
                            context
                    );

            if (status !=
                    TimeSecurityManager.Status.VALID) {

                DailyReminderScheduler
                        .onTimeRestricted(context);

                Log.w(

                        TAG,

                        "Reminders paused: " + status.name()
                );

                return;
            }

            // Restore reminders following
            // a legitimate restart, application
            // update or corrected device time.

            DailyReminderScheduler.refresh(
                    context
            );

        } catch (RuntimeException exception) {

            Log.e(

                    TAG,

                    "Unable to restore workout reminders",

                    exception
            );

            DailyReminderScheduler
                    .cancelScheduled(context);
        }
    }

    // =====================================
    // ACCOUNT OWNERSHIP
    // =====================================

    private boolean isCurrentReminderOwner(
            Context context,
            String ownerUid) {

        return AccountDeletionState.isAccountActive(

                context,

                ownerUid
        );
    }

    // =====================================
    // VALIDATE DEVICE TIME
    // =====================================

    private boolean hasValidDeviceTime(
            Context context,
            String uid) {

        if (!isCurrentReminderOwner(
                context,
                uid
        )) {

            return false;
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        context
                );

        if (status !=
                TimeSecurityManager.Status.VALID) {

            if (isCurrentReminderOwner(
                    context,
                    uid
            )) {

                DailyReminderScheduler
                        .onTimeRestricted(context);
            }

            Log.w(

                    TAG,

                    "Reminder blocked: " + status.name()
            );

            return false;
        }

        return isCurrentReminderOwner(
                context,
                uid
        );
    }

    // =====================================
    // PROCESS WORKOUT REMINDER
    // =====================================

    private void handleWorkoutReminder(
            Context context,
            Intent intent) {

        // =====================================
        // VERIFY REMINDER OWNER
        // =====================================

        String reminderOwnerUid =
                intent.getStringExtra(

                        DailyReminderScheduler
                                .EXTRA_USER_UID
                );

        if (!isCurrentReminderOwner(

                context,

                reminderOwnerUid
        )) {

            // Ignore alarms belonging to an
            // old account or deleted account.

            return;
        }

        if (!OnboardingPreferences.isCompleted(
                context
        )) {

            return;
        }

        if (!hasValidDeviceTime(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        if (!DailyGoalsPreferences
                .areRemindersEnabled(context)) {

            return;
        }

        // =====================================
        // READ SCHEDULED REMINDER INFORMATION
        // =====================================

        int type =
                intent.getIntExtra(

                        DailyReminderScheduler
                                .EXTRA_TYPE,

                        -1
                );

        long questDayMillis =
                intent.getLongExtra(

                        DailyReminderScheduler
                                .EXTRA_QUEST_DAY,

                        -1L
                );

        long scheduledTrigger =
                intent.getLongExtra(

                        DailyReminderScheduler
                                .EXTRA_TRIGGER_TIME,

                        -1L
                );

        long windowStart =
                intent.getLongExtra(

                        DailyReminderScheduler
                                .EXTRA_WINDOW_START,

                        -1L
                );

        long windowEnd =
                intent.getLongExtra(

                        DailyReminderScheduler
                                .EXTRA_WINDOW_END,

                        -1L
                );

        boolean maintenance =
                intent.getBooleanExtra(

                        DailyReminderScheduler
                                .EXTRA_MAINTENANCE,

                        false
                );

        // =====================================
        // VALIDATE REMINDER TYPE
        // =====================================

        if (type < DailyReminderScheduler.TYPE_PREPARE

                || type > DailyReminderScheduler.TYPE_DEADLINE) {

            return;
        }

        // Old application versions did not
        // attach complete schedule metadata.
        //
        // Replace those alarms instead of
        // delivering potentially outdated
        // notifications.

        if (questDayMillis <= 0L

                || scheduledTrigger <= 0L

                || windowStart <= 0L

                || windowEnd <= windowStart) {

            DailyReminderScheduler.refresh(
                    context
            );

            return;
        }

        // =====================================
        // VERIFY SCHEDULE CONSISTENCY
        // =====================================

        boolean currentReminder =
                DailyReminderScheduler.isCurrentReminder(

                        context,

                        intent
                );

        if (!isCurrentReminderOwner(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        if (!hasValidDeviceTime(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        // =====================================
        // RESTORE FUTURE REMINDER SCHEDULING
        // =====================================

        if (!currentReminder) {

            // The current alarm may be outdated
            // because of a completed quest,
            // changed schedule, delayed delivery
            // or transition to Maintenance Mode.

            DailyReminderScheduler.refresh(
                    context
            );

            return;
        }

        // Schedule the next occurrence before
        // attempting notification delivery.
        //
        // Future reminders remain scheduled even
        // when notification permission is denied.

        DailyReminderScheduler.scheduleNext(

                context,

                type
        );

        if (!isCurrentReminderOwner(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        // =====================================
        // FINAL TIME WINDOW CHECK
        // =====================================

        long now =
                System.currentTimeMillis();

        if (now < scheduledTrigger

                || now >= windowEnd) {

            return;
        }

        String title;

        String message;

        // =====================================
        // MAINTENANCE MODE REMINDER
        // =====================================

        if (maintenance) {

            if (type !=
                    DailyReminderScheduler.TYPE_START) {

                return;
            }

            if (now < windowStart) {

                return;
            }

            title =
                    "Keep Your FitX Streak Going!";

            message =
                    "Your maintenance workout is ready. "

                            + "Continue your daily targets "

                            + "whenever you're ready, "

                            + "before midnight.";

            // =====================================
            // PREPARATION REMINDER
            // =====================================

        } else if (
                type == DailyReminderScheduler.TYPE_PREPARE) {

            if (now >= windowStart) {

                return;
            }

            long minutesUntil =
                    Math.max(

                            1L,

                            (windowStart - now + 59_999L)
                                    / 60_000L
                    );

            title =
                    "Get Ready for FitX!";

            message =
                    "Your Daily Quest starts in "

                            + minutesUntil

                            + (minutesUntil == 1

                            ? " minute."

                            : " minutes.")

                            + " Get ready to move!";

            // =====================================
            // WORKOUT START REMINDER
            // =====================================

        } else if (
                type == DailyReminderScheduler.TYPE_START) {

            if (now < windowStart

                    || now > windowStart
                    + START_REMINDER_GRACE

                    || now >= windowEnd) {

                return;
            }

            title =
                    "Your FitX Workout Is Ready!";

            message =
                    "Your Daily Quest window has started. "

                            + "Start your workout now to earn "

                            + "25 XP and 1 trophy upon completion.";

            // =====================================
            // WORKOUT DEADLINE REMINDER
            // =====================================

        } else {

            long deadlineTrigger =

                    windowEnd

                            - DailyGoalsPreferences
                            .DEADLINE_REMINDER_MINUTES

                            * 60_000L;

            if (now < deadlineTrigger

                    || now >= windowEnd) {

                return;
            }

            long minutesLeft =
                    Math.max(

                            1L,

                            (windowEnd - now + 59_999L)
                                    / 60_000L
                    );

            title =
                    "Daily Quest Deadline Approaching";

            // Full reward eligibility depends
            // on workout START time, not the
            // preferred window's ending time.
            //
            // The workout must still finish
            // within the same quest cycle.

            message =
                    "You have about "

                            + minutesLeft

                            + (minutesLeft == 1

                            ? " minute"

                            : " minutes")

                            + " left to start your workout "

                            + "for the full XP and trophy reward.";
        }

        // =====================================
        // DELIVER VALIDATED NOTIFICATION
        // =====================================

        deliverNotification(

                context,

                intent,

                reminderOwnerUid,

                type,

                questDayMillis,

                title,

                message
        );
    }

    // =====================================
    // NOTIFICATION PERMISSION
    // =====================================

    private boolean canPostNotifications(
            Context context) {

        if (Build.VERSION.SDK_INT >= 33

                && ContextCompat.checkSelfPermission(

                context,

                Manifest.permission.POST_NOTIFICATIONS

        ) != PackageManager.PERMISSION_GRANTED) {

            return false;
        }

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(
                        context
                );

        return notifications.areNotificationsEnabled();
    }

    // =====================================
    // NOTIFICATION CHANNEL AVAILABILITY
    // =====================================

    private boolean isNotificationChannelEnabled(
            Context context) {

        if (Build.VERSION.SDK_INT < 26) {

            return true;
        }

        NotificationManager manager =
                (NotificationManager)
                        context.getSystemService(

                                Context.NOTIFICATION_SERVICE
                        );

        if (manager == null) {

            return false;
        }

        NotificationChannel channel =
                manager.getNotificationChannel(
                        CHANNEL_ID
                );

        return channel != null

                && channel.getImportance()

                != NotificationManager.IMPORTANCE_NONE;
    }

    // =====================================
    // BUILD AND DELIVER NOTIFICATION
    // =====================================

    private void deliverNotification(
            Context context,
            Intent originalIntent,
            String reminderOwnerUid,
            int type,
            long questDayMillis,
            String title,
            String message) {

        if (!isCurrentReminderOwner(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        if (!hasValidDeviceTime(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        if (!canPostNotifications(context)) {

            return;
        }

        createNotificationChannel(
                context
        );

        if (!isNotificationChannelEnabled(
                context
        )) {

            return;
        }

        // =====================================
        // OPEN EXISTING NOTIFICATION CENTER
        // =====================================

        Intent openCenter =
                new Intent(

                        context,

                        NotificationCenterActivity.class
                );

        openCenter.putExtra(

                DailyReminderScheduler
                        .EXTRA_USER_UID,

                reminderOwnerUid
        );

        openCenter.setFlags(

                Intent.FLAG_ACTIVITY_NEW_TASK

                        | Intent.FLAG_ACTIVITY_CLEAR_TOP

                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        PendingIntent openPendingIntent =
                PendingIntent.getActivity(

                        context,

                        5000,

                        openCenter,

                        PendingIntent.FLAG_CANCEL_CURRENT

                                | PendingIntent.FLAG_IMMUTABLE
                );

        // =====================================
        // CREATE FITX NOTIFICATION
        // =====================================

        NotificationCompat.Builder notification =
                new NotificationCompat.Builder(

                        context,

                        CHANNEL_ID
                )

                        .setSmallIcon(

                                R.drawable.ic_fitx_notification
                        )

                        .setContentTitle(
                                title
                        )

                        .setContentText(
                                message
                        )

                        .setStyle(

                                new NotificationCompat
                                        .BigTextStyle()

                                        .bigText(message)
                        )

                        .setColor(

                                Color.rgb(
                                        83,
                                        237,
                                        141
                                )
                        )

                        .setPriority(

                                NotificationCompat
                                        .PRIORITY_DEFAULT
                        )

                        .setAutoCancel(true)

                        .setContentIntent(
                                openPendingIntent
                        );

        // =====================================
        // FINAL SECURITY VALIDATION
        // =====================================

        if (!isCurrentReminderOwner(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        if (!hasValidDeviceTime(

                context,

                reminderOwnerUid
        )) {

            return;
        }

        if (!DailyReminderScheduler.isCurrentReminder(

                context,

                originalIntent
        )) {

            return;
        }

        if (!canPostNotifications(
                context
        )) {

            return;
        }

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(
                        context
                );

        int notificationId =
                NOTIFICATION_BASE + type;

        try {

            if (!isCurrentReminderOwner(

                    context,

                    reminderOwnerUid
            )) {

                return;
            }

            // =====================================
            // DISPLAY NOTIFICATION
            // =====================================

            notifications.notify(

                    notificationId,

                    notification.build()
            );

            // Account may have changed while
            // notification delivery was in progress.

            if (!isCurrentReminderOwner(

                    context,

                    reminderOwnerUid
            )) {

                notifications.cancel(
                        notificationId
                );

                return;
            }

            if (!hasValidDeviceTime(

                    context,

                    reminderOwnerUid
            )) {

                notifications.cancel(
                        notificationId
                );

                return;
            }

            // =====================================
            // SAVE ACCOUNT-SPECIFIC HISTORY
            // =====================================

            FitXNotificationStore.addDeliveredForUser(

                    context,

                    reminderOwnerUid,

                    type,

                    questDayMillis,

                    title,

                    message
            );

            // Prevent notifications from remaining
            // visible after an account change.

            if (!isCurrentReminderOwner(

                    context,

                    reminderOwnerUid
            )) {

                notifications.cancel(
                        notificationId
                );
            }

        } catch (SecurityException exception) {

            // Notification permission may have
            // been revoked during delivery.

            Log.w(

                    TAG,

                    "Notification permission unavailable",

                    exception
            );

        } catch (RuntimeException exception) {

            Log.e(

                    TAG,

                    "Unable to deliver workout notification",

                    exception
            );
        }
    }

    // =====================================
    // CREATE NOTIFICATION CHANNEL
    // =====================================

    private void createNotificationChannel(
            Context context) {

        if (Build.VERSION.SDK_INT < 26) {

            return;
        }

        NotificationChannel channel =
                new NotificationChannel(

                        CHANNEL_ID,

                        CHANNEL_NAME,

                        NotificationManager.IMPORTANCE_DEFAULT
                );

        channel.setDescription(

                "Daily Quest workout reminders"
        );

        NotificationManager manager =
                (NotificationManager)
                        context.getSystemService(

                                Context.NOTIFICATION_SERVICE
                        );

        if (manager != null) {

            manager.createNotificationChannel(
                    channel
            );
        }
    }
}