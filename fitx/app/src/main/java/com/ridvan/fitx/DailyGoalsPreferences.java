package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.Locale;

public final class DailyGoalsPreferences {

    // =====================================
    // STORAGE CONFIGURATION
    // =====================================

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

    // =====================================
    // PENDING WORKOUT SCHEDULE
    // =====================================

    private static final String KEY_PENDING_START =
            "pending_workout_start";

    private static final String KEY_PENDING_END =
            "pending_workout_end";

    private static final String KEY_PENDING_EFFECTIVE_TIME =
            "pending_workout_effective_time";

    private static final String KEY_PENDING_PREVIOUS_CYCLE =
            "pending_previous_cycle";

    // =====================================
    // DEFAULT WORKOUT CONFIGURATION
    // =====================================

    public static final int DEFAULT_START = 6 * 60;

    public static final int DEFAULT_END = 9 * 60;

    public static final int MAX_WINDOW_MINUTES = 300;

    public static final int PRE_START_MINUTES = 15;

    public static final int DEADLINE_REMINDER_MINUTES = 60;

    public static final int ON_TIME_XP = 25;

    public static final int OUTSIDE_WINDOW_XP = 20;

    private DailyGoalsPreferences() {
    }

    // =====================================
    // ACCOUNT-SPECIFIC STORAGE
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(

                context,

                PREF_NAME
        );
    }

    private static SharedPreferences prefs(
            Context context,
            String uid) {

        return UserStorage.getPreferencesForUser(

                context,

                PREF_NAME,

                uid
        );
    }

    // =====================================
    // ACCOUNT SECURITY
    // =====================================

    private static String getActiveUid(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return null;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return AccountDeletionState.isAccountActive(

                context,

                uid

        ) ? uid : null;
    }

    private static boolean canModifySchedule(
            Context context,
            String uid) {

        return uid != null

                && AccountDeletionState.isAccountActive(

                context,

                uid
        )

                && TimeSecurityManager.canEarnRewards(

                context
        )

                && AccountDeletionState.isAccountActive(

                context,

                uid
        );
    }

    // =====================================
    // INITIAL SCHEDULE CONFIGURATION
    // =====================================

    public static boolean hasConfiguredWorkoutWindow(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return false;
        }

        return hasConfiguredWorkoutWindow(

                prefs(context, uid)
        );
    }

    private static boolean hasConfiguredWorkoutWindow(
            SharedPreferences preferences) {

        if (!preferences.contains(KEY_START)

                || !preferences.contains(KEY_END)) {

            return false;
        }

        int start =
                preferences.getInt(
                        KEY_START,
                        -1
                );

        int end =
                preferences.getInt(
                        KEY_END,
                        -1
                );

        if (!isValidWindow(start, end)) {

            return false;
        }

        // Preserve valid schedules saved by
        // older versions of FitX.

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

        if (getActiveUid(context) == null) {

            return false;
        }

        return WorkoutPlanManager
                .isMaintenanceToday(context);
    }

    // =====================================
    // WORKOUT WINDOW EDITING
    // =====================================

    public static boolean canEditWorkoutWindow(
            Context context) {

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(context, uid)) {

            return false;
        }

        if (isMaintenanceMode(context)) {

            return false;
        }

        // First-time configuration does not
        // require completing a Daily Quest.

        if (!hasConfiguredWorkoutWindow(context)) {

            return canModifySchedule(

                    context,

                    uid
            );
        }

        // Existing schedules can only be
        // edited after completing the
        // current logical quest cycle.

        boolean completed =
                DailyQuestProgress
                        .isCompletedToday(context);

        return completed

                && canModifySchedule(

                context,

                uid
        );
    }

    // =====================================
    // WORKOUT WINDOW EDITING MESSAGE
    // =====================================

    public static String getWorkoutWindowEditHint(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return "Your workout account is unavailable.";
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        context
                );

        if (status !=
                TimeSecurityManager.Status.VALID) {

            return TimeSecurityManager
                    .getStatusMessage(status);
        }

        if (isMaintenanceMode(context)) {

            return "Maintenance Mode is active. "

                    + "Complete your Daily Quest anytime "

                    + "before midnight.";
        }

        if (!hasConfiguredWorkoutWindow(context)) {

            return "Choose your first workout window. "

                    + "Your schedule will apply immediately.";
        }

        if (hasPendingWorkoutWindow(context)) {

            long effectiveTime =
                    getPendingEffectiveTime(
                            context
                    );

            java.text.SimpleDateFormat formatter =
                    new java.text.SimpleDateFormat(

                            "dd MMM yyyy, hh:mm a",

                            Locale.getDefault()
                    );

            String effectiveLabel =
                    formatter.format(

                            new java.util.Date(
                                    effectiveTime
                            )
                    );

            return "Your new workout schedule "

                    + "becomes active on "

                    + effectiveLabel

                    + ".";
        }

        if (canEditWorkoutWindow(context)) {

            return "Schedule unlocked. "

                    + "Your changes will apply to "

                    + "the next eligible Daily Quest.";
        }

        return "Complete your current Daily Quest "

                + "to change your workout window.";
    }

    // =====================================
    // ACTIVE WORKOUT WINDOW
    // =====================================

    public static int getStartTime(
            Context context) {

        return getValidWindow(context)[0];
    }

    public static int getEndTime(
            Context context) {

        return getValidWindow(context)[1];
    }

    private static int[] getValidWindow(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return new int[]{

                    DEFAULT_START,

                    DEFAULT_END
            };
        }

        return getValidWindow(

                prefs(context, uid)
        );
    }

    private static int[] getValidWindow(
            SharedPreferences preferences) {

        int start =
                preferences.getInt(

                        KEY_START,

                        DEFAULT_START
                );

        int end =
                preferences.getInt(

                        KEY_END,

                        DEFAULT_END
                );

        if (!isValidWindow(start, end)) {

            return new int[]{

                    DEFAULT_START,

                    DEFAULT_END
            };
        }

        return new int[]{

                start,

                end
        };
    }

    // =====================================
    // DISPLAYED WORKOUT WINDOW
    // =====================================

    public static int getDisplayedStartTime(
            Context context) {

        return hasPendingWorkoutWindow(context)

                ? getPendingStartTime(context)

                : getStartTime(context);
    }

    public static int getDisplayedEndTime(
            Context context) {

        return hasPendingWorkoutWindow(context)

                ? getPendingEndTime(context)

                : getEndTime(context);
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

        int duration =
                endMinutes - startMinutes;

        // Overnight schedules remain unsupported.

        return duration > 0

                && duration <= MAX_WINDOW_MINUTES;
    }

    public static int getMaximumEndTime(
            int startMinutes) {

        return Math.min(

                startMinutes + MAX_WINDOW_MINUTES,

                1439
        );
    }

    // =====================================
    // SAVE FIRST WORKOUT WINDOW
    // =====================================

    public static synchronized boolean
    saveInitialWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes,
            boolean remindersEnabled) {

        if (!isValidWindow(

                startMinutes,

                endMinutes
        )) {

            return false;
        }

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        if (hasConfiguredWorkoutWindow(

                preferences
        )) {

            int[] activeWindow =
                    getValidWindow(preferences);

            // Permit an identical retry if
            // onboarding was interrupted.

            if (activeWindow[0] != startMinutes

                    || activeWindow[1] != endMinutes) {

                return false;
            }

            if (!canModifySchedule(

                    context,

                    uid
            )) {

                return false;
            }

            return preferences.edit()

                    .putBoolean(

                            KEY_REMINDERS,

                            remindersEnabled
                    )

                    .commit();
        }

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        // First-time schedules apply immediately.

        return preferences.edit()

                .putInt(

                        KEY_START,

                        startMinutes
                )

                .putInt(

                        KEY_END,

                        endMinutes
                )

                .putBoolean(

                        KEY_REMINDERS,

                        remindersEnabled
                )

                .putBoolean(

                        KEY_SCHEDULE_CONFIGURED,

                        true
                )

                .remove(KEY_PENDING_START)

                .remove(KEY_PENDING_END)

                .remove(KEY_PENDING_EFFECTIVE_TIME)

                .remove(KEY_PENDING_PREVIOUS_CYCLE)

                .commit();
    }

    // =====================================
    // SAVE WORKOUT WINDOW FROM SETTINGS
    // =====================================

    public static boolean saveWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes) {

        if (!isValidWindow(

                startMinutes,

                endMinutes
        )) {

            return false;
        }

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        if (!canEditWorkoutWindow(context)) {

            return false;
        }

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        if (!hasConfiguredWorkoutWindow(

                preferences
        )) {

            boolean remindersEnabled =
                    preferences.getBoolean(

                            KEY_REMINDERS,

                            true
                    );

            synchronized (DailyGoalsPreferences.class) {

                if (!canModifySchedule(

                        context,

                        uid
                )) {

                    return false;
                }

                // Do not overwrite a schedule
                // configured by another operation.

                if (hasConfiguredWorkoutWindow(

                        preferences
                )) {

                    return false;
                }

                return preferences.edit()

                        .putInt(

                                KEY_START,

                                startMinutes
                        )

                        .putInt(

                                KEY_END,

                                endMinutes
                        )

                        .putBoolean(

                                KEY_REMINDERS,

                                remindersEnabled
                        )

                        .putBoolean(

                                KEY_SCHEDULE_CONFIGURED,

                                true
                        )

                        .remove(KEY_PENDING_START)

                        .remove(KEY_PENDING_END)

                        .remove(KEY_PENDING_EFFECTIVE_TIME)

                        .remove(KEY_PENDING_PREVIOUS_CYCLE)

                        .commit();
            }
        }

        // Existing schedules must be staged.
        // Never immediately replace the active
        // workout window during a quest cycle.

        return stageWorkoutWindow(

                context,

                startMinutes,

                endMinutes,

                uid
        );
    }

    // =====================================
    // REMINDER PREFERENCES
    // =====================================

    public static boolean areRemindersEnabled(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        if (!hasConfiguredWorkoutWindow(

                preferences
        )) {

            return false;
        }

        return preferences.getBoolean(

                KEY_REMINDERS,

                true
        );
    }

    public static synchronized void
    setRemindersEnabled(
            Context context,
            boolean enabled) {

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return;
        }

        boolean saved =
                prefs(context, uid).edit()

                        .putBoolean(

                                KEY_REMINDERS,

                                enabled
                        )

                        .commit();

        if (!saved) {

            throw new IllegalStateException(

                    "Unable to save reminder settings"
            );
        }
    }

    // =====================================
    // CHECK PENDING WORKOUT SCHEDULE
    // =====================================

    public static boolean hasPendingWorkoutWindow(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return false;
        }

        return hasPendingWorkoutWindow(

                prefs(context, uid)
        );
    }

    private static boolean hasPendingWorkoutWindow(
            SharedPreferences preferences) {

        if (!preferences.contains(

                KEY_PENDING_START
        )

                || !preferences.contains(

                KEY_PENDING_END
        )) {

            return false;
        }

        int start =
                preferences.getInt(

                        KEY_PENDING_START,

                        -1
                );

        int end =
                preferences.getInt(

                        KEY_PENDING_END,

                        -1
                );

        return isValidWindow(start, end)

                && preferences.getLong(

                KEY_PENDING_EFFECTIVE_TIME,

                0L

        ) > 0L;
    }

    // =====================================
    // PENDING START TIME
    // =====================================

    public static int getPendingStartTime(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return DEFAULT_START;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        return preferences.getInt(

                KEY_PENDING_START,

                getValidWindow(preferences)[0]
        );
    }

    // =====================================
    // PENDING END TIME
    // =====================================

    public static int getPendingEndTime(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return DEFAULT_END;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        return preferences.getInt(

                KEY_PENDING_END,

                getValidWindow(preferences)[1]
        );
    }

    // =====================================
    // PENDING SCHEDULE ACTIVATION TIME
    // =====================================

    public static long getPendingEffectiveTime(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return 0L;
        }

        return prefs(context, uid).getLong(

                KEY_PENDING_EFFECTIVE_TIME,

                0L
        );
    }

    // =====================================
    // PREVIOUS QUEST CYCLE START
    // =====================================

    public static long getPendingPreviousCycleStart(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return 0L;
        }

        return prefs(context, uid).getLong(

                KEY_PENDING_PREVIOUS_CYCLE,

                0L
        );
    }

    // =====================================
    // STAGE NEW WORKOUT WINDOW
    // =====================================

    public static boolean stageWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes) {

        String uid =
                getActiveUid(context);

        return stageWorkoutWindow(

                context,

                startMinutes,

                endMinutes,

                uid
        );
    }

    private static boolean stageWorkoutWindow(
            Context context,
            int startMinutes,
            int endMinutes,
            String uid) {

        if (!isValidWindow(

                startMinutes,

                endMinutes
        )) {

            return false;
        }

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        if (!hasConfiguredWorkoutWindow(context)

                || !canEditWorkoutWindow(context)) {

            return false;
        }

        // Resolve the workout plan and cycle
        // before acquiring the preference lock.
        //
        // Avoid nested locks between the
        // workout plan manager and this class.

        Calendar currentCycle =
                QuestCycleManager.getCurrentCycle(

                        context,

                        false
                );

        long previousCycleStart =
                currentCycle.getTimeInMillis();

        String currentCycleKey =
                QuestCycleManager.getDateKey(

                        currentCycle
                );

        // A genuine completed quest must exist.

        if (!DailyQuestProgress.isCompletedForKey(

                context,

                currentCycleKey
        )) {

            return false;
        }

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        synchronized (DailyGoalsPreferences.class) {

            if (!canModifySchedule(

                    context,

                    uid
            )) {

                return false;
            }

            long now =
                    System.currentTimeMillis();

            boolean hasPending =
                    hasPendingWorkoutWindow(

                            preferences
                    );

            long existingEffectiveTime =
                    preferences.getLong(

                            KEY_PENDING_EFFECTIVE_TIME,

                            0L
                    );

            // If an existing pending schedule
            // is already due, resolve it first
            // before allowing additional edits.

            if (hasPending

                    && existingEffectiveTime <= now) {

                return false;
            }

            // Saving an identical pending
            // schedule is a harmless retry.

            if (hasPending

                    && preferences.getInt(

                    KEY_PENDING_START,

                    -1

            ) == startMinutes

                    && preferences.getInt(

                    KEY_PENDING_END,

                    -1

            ) == endMinutes) {

                return true;
            }

            int[] activeWindow =
                    getValidWindow(preferences);

            // Verify that the previously
            // evaluated cycle is still current.

            if (hasPending) {

                long preservedStart =
                        preferences.getLong(

                                KEY_PENDING_PREVIOUS_CYCLE,

                                0L
                        );

                if (preservedStart > 0L

                        && preservedStart
                        != previousCycleStart) {

                    return false;
                }

            } else {

                Calendar expectedCycle =
                        Calendar.getInstance();

                expectedCycle.setTimeInMillis(
                        now
                );

                expectedCycle.set(

                        Calendar.HOUR_OF_DAY,

                        activeWindow[0] / 60
                );

                expectedCycle.set(

                        Calendar.MINUTE,

                        activeWindow[0] % 60
                );

                expectedCycle.set(

                        Calendar.SECOND,

                        0
                );

                expectedCycle.set(

                        Calendar.MILLISECOND,

                        0
                );

                if (expectedCycle.getTimeInMillis()
                        > now) {

                    expectedCycle.add(

                            Calendar.DAY_OF_YEAR,

                            -1
                    );

                    expectedCycle.set(

                            Calendar.HOUR_OF_DAY,

                            activeWindow[0] / 60
                    );

                    expectedCycle.set(

                            Calendar.MINUTE,

                            activeWindow[0] % 60
                    );
                }

                if (!currentCycleKey.equals(

                        QuestCycleManager.getDateKey(

                                expectedCycle
                        )
                )) {

                    return false;
                }
            }

            // If no pending schedule exists,
            // saving the active window again
            // should not create a new schedule.

            if (!hasPending

                    && activeWindow[0] == startMinutes

                    && activeWindow[1] == endMinutes) {

                return true;
            }

            // =====================================
            // CALCULATE NEXT ELIGIBLE CYCLE
            // =====================================

            Calendar nextCycle =
                    (Calendar) currentCycle.clone();

            nextCycle.add(

                    Calendar.DAY_OF_YEAR,

                    1
            );

            nextCycle.set(

                    Calendar.HOUR_OF_DAY,

                    startMinutes / 60
            );

            nextCycle.set(

                    Calendar.MINUTE,

                    startMinutes % 60
            );

            nextCycle.set(

                    Calendar.SECOND,

                    0
            );

            nextCycle.set(

                    Calendar.MILLISECOND,

                    0
            );

            // Never activate a new schedule
            // immediately if its calculated
            // starting time has already passed.

            while (nextCycle.getTimeInMillis()
                    <= now) {

                nextCycle.add(

                        Calendar.DAY_OF_YEAR,

                        1
                );

                nextCycle.set(

                        Calendar.HOUR_OF_DAY,

                        startMinutes / 60
                );

                nextCycle.set(

                        Calendar.MINUTE,

                        startMinutes % 60
                );
            }

            long effectiveTime =
                    nextCycle.getTimeInMillis();

            // =====================================
            // FINAL SECURITY CHECK
            // =====================================

            if (!canModifySchedule(

                    context,

                    uid
            )) {

                return false;
            }

            if (effectiveTime <=
                    System.currentTimeMillis()) {

                return false;
            }

            // Preserve the existing quest cycle
            // until the pending schedule begins.

            return preferences.edit()

                    .putInt(

                            KEY_PENDING_START,

                            startMinutes
                    )

                    .putInt(

                            KEY_PENDING_END,

                            endMinutes
                    )

                    .putLong(

                            KEY_PENDING_EFFECTIVE_TIME,

                            effectiveTime
                    )

                    .putLong(

                            KEY_PENDING_PREVIOUS_CYCLE,

                            previousCycleStart
                    )

                    .commit();
        }
    }

    // =====================================
    // CHECK PENDING ACTIVATION ELIGIBILITY
    // =====================================

    public static boolean isPendingWindowDue(
            Context context) {

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        return hasPendingWorkoutWindow(

                preferences
        )

                && System.currentTimeMillis()

                >= preferences.getLong(

                KEY_PENDING_EFFECTIVE_TIME,

                Long.MAX_VALUE
        );
    }

    // =====================================
    // SECURE PENDING SCHEDULE ACTIVATION
    // =====================================

    public static synchronized boolean
    activatePendingWorkoutWindow(
            Context context) {

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        if (!hasPendingWorkoutWindow(

                preferences
        )) {

            return false;
        }

        long effectiveTime =
                preferences.getLong(

                        KEY_PENDING_EFFECTIVE_TIME,

                        0L
                );

        if (effectiveTime <= 0L

                || System.currentTimeMillis()
                < effectiveTime) {

            return false;
        }

        int startMinutes =
                preferences.getInt(

                        KEY_PENDING_START,

                        -1
                );

        int endMinutes =
                preferences.getInt(

                        KEY_PENDING_END,

                        -1
                );

        if (!isValidWindow(

                startMinutes,

                endMinutes
        )) {

            return false;
        }

        // Never activate a schedule while
        // device time or account ownership
        // is invalid.

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        if (System.currentTimeMillis()
                < effectiveTime) {

            return false;
        }

        // Activate the new schedule and remove
        // pending information in one operation.

        return preferences.edit()

                .putInt(

                        KEY_START,

                        startMinutes
                )

                .putInt(

                        KEY_END,

                        endMinutes
                )

                .putBoolean(

                        KEY_SCHEDULE_CONFIGURED,

                        true
                )

                .remove(KEY_PENDING_START)

                .remove(KEY_PENDING_END)

                .remove(KEY_PENDING_EFFECTIVE_TIME)

                .remove(KEY_PENDING_PREVIOUS_CYCLE)

                .commit();
    }

    // =====================================
    // WORKOUT START TIME VALIDATION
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
            long workoutStartTimeMillis) {

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        if (workoutStartTimeMillis <= 0L

                || workoutStartTimeMillis
                > System.currentTimeMillis()) {

            return false;
        }

        boolean maintenance =
                isMaintenanceMode(context);

        Calendar workoutStart =
                Calendar.getInstance();

        workoutStart.setTimeInMillis(

                workoutStartTimeMillis
        );

        // Maintenance permits workouts at
        // any time within the calendar day.

        if (maintenance) {

            Calendar today =
                    Calendar.getInstance();

            return workoutStart.get(Calendar.YEAR)

                    == today.get(Calendar.YEAR)

                    && workoutStart.get(

                    Calendar.DAY_OF_YEAR

            ) == today.get(

                    Calendar.DAY_OF_YEAR
            )

                    && canModifySchedule(

                    context,

                    uid
            );
        }

        // Default timings do not qualify
        // for full XP until configured.

        if (!hasConfiguredWorkoutWindow(context)) {

            return false;
        }

        // Resolve pending schedule activation
        // before checking reward eligibility.

        Calendar currentCycle =
                QuestCycleManager.getCurrentCycle(

                        context,

                        false
                );

        if (!canModifySchedule(

                context,

                uid
        )) {

            return false;
        }

        SharedPreferences preferences =
                prefs(context, uid);

        // A pending schedule that is overdue
        // but has not activated must not
        // authorize full rewards.

        if (hasPendingWorkoutWindow(

                preferences
        )

                && System.currentTimeMillis()

                >= preferences.getLong(

                KEY_PENDING_EFFECTIVE_TIME,

                Long.MAX_VALUE
        )) {

            return false;
        }

        // Full reward eligibility belongs
        // to the current logical quest cycle.

        String workoutDate =
                QuestCycleManager.getDateKey(

                        workoutStart
                );

        String cycleDate =
                QuestCycleManager.getDateKey(

                        currentCycle
                );

        if (!workoutDate.equals(cycleDate)) {

            return false;
        }

        int minutes =

                workoutStart.get(

                        Calendar.HOUR_OF_DAY

                ) * 60

                        + workoutStart.get(

                        Calendar.MINUTE
                );

        int[] activeWindow =
                getValidWindow(preferences);

        boolean withinWindow =

                minutes >= activeWindow[0]

                        && minutes <= activeWindow[1];

        return withinWindow

                && canModifySchedule(

                context,

                uid
        );
    }

    // =====================================
    // XP REWARD PREVIEW
    // =====================================

    public static int getCompletionXp(
            Context context) {

        String uid =
                getActiveUid(context);

        if (!canModifySchedule(

                context,

                uid
        )) {

            return 0;
        }

        // This method provides the current
        // reward preview for the home screen.
        //
        // Actual quest rewards are determined
        // using the workout session's saved
        // starting time.

        return isWithinWorkoutWindow(context)

                ? ON_TIME_XP

                : OUTSIDE_WINDOW_XP;
    }

    // =====================================
    // TIME FORMATTING
    // =====================================

    public static String formatTime(
            int totalMinutes) {

        if (totalMinutes < 0

                || totalMinutes >= 1440) {

            return "Select time";
        }

        int hour =
                totalMinutes / 60;

        int minute =
                totalMinutes % 60;

        int displayHour =
                hour % 12;

        if (displayHour == 0) {

            displayHour = 12;
        }

        String period =

                hour < 12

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

    // =====================================
    // DURATION FORMATTING
    // =====================================

    public static String formatDuration(
            int minutes) {

        minutes =
                Math.max(0, minutes);

        int hours =
                minutes / 60;

        int remainingMinutes =
                minutes % 60;

        if (hours == 0) {

            return remainingMinutes + "m";
        }

        if (remainingMinutes == 0) {

            return hours + "h";
        }

        return hours

                + "h "

                + remainingMinutes

                + "m";
    }

    // =====================================
    // HOME SCREEN STATUS
    // =====================================

    public static String getHomeStatus(
            Context context) {

        String uid =
                getActiveUid(context);

        if (uid == null) {

            return "Workout account unavailable";
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(

                        context
                );

        if (status !=
                TimeSecurityManager.Status.VALID) {

            return TimeSecurityManager
                    .getStatusMessage(status);
        }

        if (DailyQuestProgress.isCompletedToday(

                context
        )) {

            return "Quest completed · Resets in "

                    + DailyQuestProgress
                    .getResetCountdown(context);
        }

        if (isMaintenanceMode(context)) {

            return "Maintenance Mode · Resets in "

                    + DailyQuestProgress
                    .getResetCountdown(context);
        }

        if (!hasConfiguredWorkoutWindow(context)) {

            return "Choose your workout window "

                    + "in Daily Goals.";
        }

        Calendar currentCycle =
                QuestCycleManager.getCurrentCycle(

                        context,

                        false
                );

        Calendar now =
                Calendar.getInstance();

        String currentDate =
                QuestCycleManager.getDateKey(now);

        String cycleDate =
                QuestCycleManager.getDateKey(

                        currentCycle
                );

        int currentMinutes =

                now.get(Calendar.HOUR_OF_DAY) * 60

                        + now.get(Calendar.MINUTE);

        int start =
                getStartTime(context);

        int end =
                getEndTime(context);

        // Before the new scheduled start,
        // the previous incomplete quest
        // remains available for reduced XP.

        if (!currentDate.equals(cycleDate)) {

            return "Previous quest available for 20 XP. "

                    + "Next reset in "

                    + DailyQuestProgress
                    .getResetCountdown(context);
        }

        if (currentMinutes >= start

                && currentMinutes <= end) {

            return "Full XP window: "

                    + formatDuration(

                    Math.max(

                            0,

                            end - currentMinutes
                    )
            )

                    + " remaining";
        }

        return "Outside full XP window. "

                + "Complete your quest for 20 XP.";
    }

    // =====================================
    // ACCOUNT DELETION STORAGE BARRIER
    // =====================================

    public static synchronized void awaitStorageIdle() {

        // Wait for any active synchronized
        // schedule or reminder storage operation.
        //
        // AccountDeletionManager must invoke
        // this after marking the account
        // for deletion.
    }
}