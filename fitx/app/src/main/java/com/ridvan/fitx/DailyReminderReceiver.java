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

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.util.Calendar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class DailyReminderReceiver
        extends BroadcastReceiver {

    private static final String CHANNEL_ID =
            "fitx_daily_quest_reminders";

    private static final String CHANNEL_NAME =
            "Daily Quest Reminders";

    @Override
    public void onReceive(
            Context context,
            Intent intent) {

        if (intent == null) {

            return;
        }

        String action = intent.getAction();

        // Restore reminders after system changes.

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)

                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)

                || Intent.ACTION_TIME_CHANGED.equals(action)

                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {

            DailyReminderScheduler.refresh(context);

            return;
        }

        if (!DailyReminderScheduler.ACTION_REMINDER
                .equals(action)) {

            return;
        }
        // VERIFY REMINDER OWNER

        String reminderOwnerUid =
                intent.getStringExtra(
                        DailyReminderScheduler.EXTRA_USER_UID
                );

        if (!isCurrentReminderOwner(reminderOwnerUid)) {

            return;
        }

        if (!OnboardingPreferences.isCompleted(context)) {

            return;
        }

        int type = intent.getIntExtra(

                DailyReminderScheduler.EXTRA_TYPE,

                -1
        );

        long questDayMillis = intent.getLongExtra(

                DailyReminderScheduler.EXTRA_QUEST_DAY,

                -1L
        );

        if (type < DailyReminderScheduler.TYPE_PREPARE ||

                type > DailyReminderScheduler.TYPE_DEADLINE ||

                questDayMillis < 0L) {

            return;
        }

        // Continue future reminder scheduling.

        DailyReminderScheduler.scheduleNext(
                context,
                type
        );

        if (!DailyGoalsPreferences
                .areRemindersEnabled(context)) {

            return;
        }

        Calendar questDay =
                Calendar.getInstance();

        questDay.setTimeInMillis(
                questDayMillis
        );

        if (DailyQuestProgress.isCompletedOn(
                context,
                questDay)) {

            return;
        }

        long now =
                System.currentTimeMillis();

        long windowStart =
                DailyReminderScheduler.getQuestTime(

                        context,

                        questDay,

                        true
                );

        long windowEnd =
                DailyReminderScheduler.getQuestTime(

                        context,

                        questDay,

                        false
                );

        boolean maintenance =
                DailyReminderScheduler
                        .isMaintenance(context);

        String title;

        String message;

        // =====================================
        // MAINTENANCE REMINDER
        // =====================================

        if (maintenance) {

            // Ignore obsolete regular reminders.

            if (type !=
                    DailyReminderScheduler.TYPE_START) {

                return;
            }

            if (now < windowStart ||
                    now >= windowEnd) {

                return;
            }

            long preferredTime =
                    DailyReminderScheduler.getTriggerTime(

                            context,

                            questDay,

                            type
                    );

            if (now < preferredTime) {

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
            // REGULAR PREPARATION REMINDER
            // =====================================

        } else if (type ==
                DailyReminderScheduler.TYPE_PREPARE) {

            if (now >= windowStart ||

                    now < windowStart - 60 * 60_000L) {

                return;
            }

            long minutesUntil = Math.max(

                    1L,

                    (windowStart - now + 59_999L)
                            / 60_000L
            );

            title = "Get Ready for FitX!";

            message =
                    "Your Daily Quest starts in "

                            + minutesUntil

                            + (minutesUntil == 1

                            ? " minute."

                            : " minutes.")

                            + " Get ready to move!";

            // =====================================
            // REGULAR START REMINDER
            // =====================================

        } else if (type ==
                DailyReminderScheduler.TYPE_START) {

            if (now < windowStart ||

                    now > windowStart + 30 * 60_000L ||

                    now >= windowEnd) {

                return;
            }

            title =
                    "Your FitX Workout Is Ready!";

            message =
                    "Your Daily Quest window has started. "

                            + "Complete it to earn full XP!";

            // =====================================
            // REGULAR DEADLINE REMINDER
            // =====================================

        } else {

            long deadlineTrigger =
                    windowEnd - 60 * 60_000L;

            if (now < deadlineTrigger ||
                    now >= windowEnd) {

                return;
            }

            long minutesLeft = Math.max(

                    1L,

                    (windowEnd - now + 59_999L)
                            / 60_000L
            );

            title =
                    "Daily Quest Deadline Approaching";

            message =
                    "You have about "

                            + minutesLeft

                            + (minutesLeft == 1

                            ? " minute"

                            : " minutes")

                            + " to finish your Daily Quest "

                            + "for full XP.";
        }

        // =====================================
        // NOTIFICATION PERMISSION
        // =====================================

        if (Build.VERSION.SDK_INT >= 33 &&

                ContextCompat.checkSelfPermission(

                        context,

                        Manifest.permission.POST_NOTIFICATIONS

                ) != PackageManager.PERMISSION_GRANTED) {

            return;
        }

        NotificationManagerCompat notifications =
                NotificationManagerCompat.from(context);

        if (!notifications.areNotificationsEnabled()) {

            return;
        }

        createNotificationChannel(context);

        if (Build.VERSION.SDK_INT >= 26) {

            NotificationManager manager =
                    (NotificationManager)
                            context.getSystemService(
                                    Context.NOTIFICATION_SERVICE
                            );

            if (manager != null) {

                NotificationChannel channel =
                        manager.getNotificationChannel(
                                CHANNEL_ID
                        );

                if (channel != null &&

                        channel.getImportance() ==
                                NotificationManager.IMPORTANCE_NONE) {

                    return;
                }
            }
        }

        // =====================================
        // OPEN NOTIFICATION CENTER
        // =====================================

        Intent openCenter =
                new Intent(
                        context,
                        NotificationCenterActivity.class
                );
        openCenter.putExtra(
                DailyReminderScheduler.EXTRA_USER_UID,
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

        NotificationCompat.Builder notification =
                new NotificationCompat.Builder(
                        context,
                        CHANNEL_ID
                )

                        .setSmallIcon(
                                R.drawable.ic_fitx_notification
                        )

                        .setContentTitle(title)

                        .setContentText(message)

                        .setStyle(
                                new NotificationCompat
                                        .BigTextStyle()
                                        .bigText(message)
                        )

                        .setColor(
                                Color.rgb(83, 237, 141)
                        )

                        .setPriority(
                                NotificationCompat.PRIORITY_DEFAULT
                        )

                        .setAutoCancel(true)

                        .setContentIntent(openPendingIntent);
        try {

            if (!isCurrentReminderOwner(reminderOwnerUid)) {

                return;
            }

            notifications.notify(
                    4000 + type,
                    notification.build()
            );

            FitXNotificationStore.addDeliveredForUser(
                    context,
                    reminderOwnerUid,
                    type,
                    questDayMillis,
                    title,
                    message
            );

        } catch (SecurityException ignored) {

            // Notification permission may have
            // been revoked while posting.
        }
    }
    private boolean isCurrentReminderOwner(String ownerUid) {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && ownerUid != null
                && ownerUid.equals(user.getUid());
    }

    // =====================================
    // NOTIFICATION CHANNEL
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

            manager.createNotificationChannel(channel);
        }
    }
}