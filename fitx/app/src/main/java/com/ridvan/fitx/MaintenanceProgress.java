package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class MaintenanceProgress {

    private static final String PREFS =
            "fitx_maintenance_progress";

    private MaintenanceProgress() {
    }

    // =====================================
    // STORAGE
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
        );
    }

    private static String getKey(
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        return plan.dateKey + "_" + exerciseId;
    }

    // =====================================
    // DAILY EXERCISE TARGETS
    // =====================================

    public static int getTarget(
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        if (plan == null ||
                !plan.maintenance) {

            return 0;
        }

        if (FitnessPreferences.SQUAT
                .equals(exerciseId)) {

            return plan.squat.getTotalTarget();
        }

        if (FitnessPreferences.PUSHUP
                .equals(exerciseId)) {

            return plan.pushUp.getTotalTarget();
        }

        if (FitnessPreferences.PLANK
                .equals(exerciseId)) {

            return plan.plank.getTotalTarget();
        }

        return 0;
    }

    // =====================================
    // READ SAVED PROGRESS
    // =====================================

    public static int getProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        int target =
                getTarget(plan, exerciseId);

        if (target <= 0) {

            return 0;
        }

        int progress = prefs(context).getInt(

                getKey(
                        plan,
                        exerciseId
                ),

                0
        );

        return Math.max(

                0,

                Math.min(
                        target,
                        progress
                )
        );
    }

    public static int getRemaining(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        return Math.max(

                0,

                getTarget(plan, exerciseId) -

                        getProgress(
                                context,
                                plan,
                                exerciseId
                        )
        );
    }

    // =====================================
    // SAVE VERIFIED PROGRESS
    // =====================================

    public static synchronized int
    addVerifiedProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId,
            int amount) {

        if (plan == null ||
                !plan.maintenance ||
                !plan.isToday() ||
                amount <= 0) {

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

        int current = getProgress(
                context,
                plan,
                exerciseId
        );

        int accepted = Math.min(

                amount,

                target - current
        );

        if (accepted <= 0) {

            return 0;
        }

        boolean saved = prefs(context).edit()

                .putInt(

                        getKey(
                                plan,
                                exerciseId
                        ),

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

    // =====================================
    // INDIVIDUAL EXERCISE COMPLETION
    // =====================================

    public static boolean isExerciseComplete(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        return getTarget(
                plan,
                exerciseId
        ) > 0 &&

                getRemaining(
                        context,
                        plan,
                        exerciseId
                ) == 0;
    }

    // =====================================
    // COMPLETE DAILY TARGETS
    // =====================================

    public static boolean isReady(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {

        return plan != null &&
                plan.maintenance &&
                plan.isToday() &&

                WorkoutPlanManager.isActivePlan(
                        context,
                        plan
                ) &&

                isExerciseComplete(
                        context,
                        plan,
                        FitnessPreferences.SQUAT
                ) &&

                isExerciseComplete(
                        context,
                        plan,
                        FitnessPreferences.PUSHUP
                ) &&

                isExerciseComplete(
                        context,
                        plan,
                        FitnessPreferences.PLANK
                );
    }

    // =====================================
    // CHECK EXISTING DAILY PROGRESS
    // =====================================

    public static boolean hasProgress(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {

        if (plan == null ||
                !plan.maintenance) {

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

    // =====================================
    // HOME DISPLAY
    // =====================================

    public static String getProgressLabel(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        int completed = getProgress(
                context,
                plan,
                exerciseId
        );

        int target = getTarget(
                plan,
                exerciseId
        );

        String unit =
                FitnessPreferences.PLANK
                        .equals(exerciseId)

                        ? " sec"

                        : " reps";

        return completed +
                " / " +
                target +
                unit;
    }

    // =====================================
    // PROGRESS PERCENTAGE
    // =====================================

    public static int getProgressPercentage(
            Context context,
            WorkoutPlanManager.DailyPlan plan,
            String exerciseId) {

        int target =
                getTarget(plan, exerciseId);

        if (target <= 0) {

            return 0;
        }

        int progress = getProgress(
                context,
                plan,
                exerciseId
        );

        return Math.min(
                100,
                Math.round(
                        progress * 100f / target
                )
        );
    }
}