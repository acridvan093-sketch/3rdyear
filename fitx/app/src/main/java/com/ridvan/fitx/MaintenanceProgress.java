package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class MaintenanceProgress {

    private static final String PREFS =
            "fitx_maintenance_progress";

    private MaintenanceProgress() {
    }

    // ACCOUNT-SPECIFIC STORAGE

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREFS
        );
    }

    private static String getKey(
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        return plan.dateKey + "_" + exerciseId;
    }

    // DAILY EXERCISE TARGETS

    public static int getTarget(
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        if (plan == null || !plan.maintenance) {

            return 0;
        }

        if (FitnessPreferences.SQUAT.equals(exerciseId)) {

            return plan.squat.getTotalTarget();
        }

        if (FitnessPreferences.PUSHUP.equals(exerciseId)) {

            return plan.pushUp.getTotalTarget();
        }

        if (FitnessPreferences.PLANK.equals(exerciseId)) {

            return plan.plank.getTotalTarget();
        }

        return 0;
    }

    // READ SAVED PROGRESS

    public static int getProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        int target =
                getTarget(plan, exerciseId);

        if (target <= 0

                || !UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        int progress = prefs(context).getInt(
                getKey(plan, exerciseId),
                0
        );

        return Math.max(
                0,
                Math.min(target, progress)
        );
    }

    public static int getRemaining(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        return Math.max(
                0,

                getTarget(plan, exerciseId)

                        - getProgress(
                        context,
                        plan,
                        exerciseId
                )
        );
    }

    // SAVE VERIFIED MAINTENANCE PROGRESS

    public static int addVerifiedProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId,
            int amount) {

        if (plan == null

                || !plan.maintenance

                || amount <= 0

                || !UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        String uid =
                UserStorage.getCurrentUserId();

        return addVerifiedProgress(
                context,
                plan,
                exerciseId,
                amount,
                uid
        );
    }

    // EXPLICIT SESSION OWNER

    public static int addVerifiedProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId,
            int amount,
            String uid) {

        if (plan == null

                || !plan.maintenance

                || amount <= 0) {

            return 0;
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return 0;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return 0;
        }

        if (!plan.isCurrentCycle(context)) {

            return 0;
        }

        if (!WorkoutPlanManager.isActivePlan(
                context,
                plan
        )) {

            return 0;
        }

        if (DailyQuestProgress.isCompletedToday(
                context
        )) {

            return 0;
        }

        int target =
                getTarget(plan, exerciseId);

        if (target <= 0) {

            return 0;
        }

        synchronized (MaintenanceProgress.class) {

            if (!AccountDeletionState.isAccountActive(
                    context,
                    uid
            )) {

                return 0;
            }

            if (!TimeSecurityManager.canEarnRewards(
                    context
            )) {

                return 0;
            }

            if (!plan.isCurrentCycle(context)) {

                return 0;
            }

            SharedPreferences preferences =
                    UserStorage.getPreferencesForUser(
                            context,
                            PREFS,
                            uid
                    );

            String progressKey =
                    getKey(plan, exerciseId);

            int current = preferences.getInt(
                    progressKey,
                    0
            );

            current = Math.max(
                    0,
                    Math.min(target, current)
            );

            int accepted = Math.min(
                    amount,
                    target - current
            );

            if (accepted <= 0) {

                return 0;
            }

            // FINAL VALIDATION BEFORE WRITING

            if (!TimeSecurityManager.canEarnRewards(
                    context
            )) {

                return 0;
            }

            if (!AccountDeletionState.isAccountActive(
                    context,
                    uid
            )) {

                return 0;
            }

            boolean saved = preferences.edit()

                    .putInt(
                            progressKey,
                            current + accepted
                    )

                    .commit();

            if (!saved) {

                throw new IllegalStateException(
                        "Unable to save maintenance progress"
                );
            }

            return accepted;
        }
    }

    // INDIVIDUAL EXERCISE COMPLETION

    public static boolean isExerciseComplete(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        return getTarget(plan, exerciseId) > 0

                && getRemaining(
                context,
                plan,
                exerciseId
        ) == 0;
    }

    // COMPLETE DAILY TARGETS

    public static boolean isReady(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {

        if (plan == null

                || !plan.maintenance

                || !UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        String uid =
                UserStorage.getCurrentUserId();

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        return plan.isCurrentCycle(context)

                && WorkoutPlanManager.isActivePlan(
                context,
                plan
        )

                && isExerciseComplete(
                context,
                plan,
                FitnessPreferences.SQUAT
        )

                && isExerciseComplete(
                context,
                plan,
                FitnessPreferences.PUSHUP
        )

                && isExerciseComplete(
                context,
                plan,
                FitnessPreferences.PLANK
        )

                && AccountDeletionState.isAccountActive(
                context,
                uid
        );
    }

    // CHECK EXISTING PROGRESS

    public static boolean hasProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {

        if (plan == null

                || !plan.maintenance

                || !UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        for (WorkoutPlanManager.ExercisePlan exercise :
                plan.getExercises()) {

            if (getProgress(
                    context,
                    plan,
                    exercise.exerciseId
            ) > 0) {

                return true;
            }
        }

        return false;
    }

    // PROGRESS DISPLAY

    public static String getProgressLabel(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        int completed =
                getProgress(
                        context,
                        plan,
                        exerciseId
                );

        int target =
                getTarget(plan, exerciseId);

        String unit =
                FitnessPreferences.PLANK.equals(exerciseId)

                        ? " sec"

                        : " reps";

        return completed
                + " / "
                + target
                + unit;
    }

    public static int getProgressPercentage(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        int target =
                getTarget(plan, exerciseId);

        if (target <= 0) {

            return 0;
        }

        int progress =
                getProgress(
                        context,
                        plan,
                        exerciseId
                );

        return Math.min(
                100,
                Math.round(progress * 100f / target)
        );
    }

    // ACCOUNT DELETION STORAGE BARRIER

    public static synchronized void awaitStorageIdle() {
    }
}