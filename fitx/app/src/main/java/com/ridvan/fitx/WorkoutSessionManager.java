package com.ridvan.fitx;

import android.content.Context;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;


public final class WorkoutSessionManager {

    private final Context context;
    private final String sessionUserUid;

    private final WorkoutPlanManager.DailyPlan plan;

    private final WorkoutPlanManager.ExercisePlan[]
            exercises;

    // Workout position.

    private int exerciseIndex = 0;
    private int setIndex = 0;

    // Current set or exercise progress.

    private int progress = 0;

    // Last cumulative value received from detector.

    private int lastDetectorCount = 0;

    // Session-only totals:
    // Squats, push-ups and plank seconds.

    private final int[] sessionProgress =
            new int[3];

    private boolean finished = false;

    // =====================================
    // CONSTRUCTOR
    // =====================================

    public WorkoutSessionManager(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {
        sessionUserUid = UserStorage.getCurrentUserId();

        if (plan == null ||
                !plan.canStart() ||
                !plan.isToday()) {

            throw new IllegalArgumentException(
                    "Invalid workout plan"
            );
        }

        if (!WorkoutPlanManager.isActivePlan(
                context,
                plan
        )) {

            throw new IllegalArgumentException(
                    "Workout plan has not been started"
            );
        }

        if (DailyQuestProgress.isCompletedToday(
                context
        )) {

            throw new IllegalStateException(
                    "Today's Daily Quest is complete"
            );
        }

        this.context =
                context.getApplicationContext();

        this.plan = plan;

        this.exercises =
                plan.getExercises();

        skipCompletedMaintenanceExercises();
    }
    public boolean isCurrentSessionUser() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && sessionUserUid.equals(user.getUid());
    }

    // =====================================
    // WORKOUT INFORMATION
    // =====================================

    public WorkoutPlanManager.DailyPlan getPlan() {

        return plan;
    }

    public boolean isMaintenance() {

        return plan.maintenance;
    }

    public boolean isExpired() {

        return !isCurrentSessionUser()
                || !plan.isToday();
    }

    public boolean isFinished() {

        return finished;
    }

    public WorkoutPlanManager.ExercisePlan
    currentExercise() {

        if (finished ||
                exerciseIndex >= exercises.length) {

            return null;
        }

        return exercises[exerciseIndex];
    }

    public String getCurrentExerciseId() {

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        return exercise == null

                ? ""

                : exercise.exerciseId;
    }

    public boolean isKneePushup() {

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        return exercise != null &&

                exercise.variation ==
                        WorkoutPlanManager
                                .Variation.KNEE_PUSHUPS;
    }

    public boolean isPlank() {

        return FitnessPreferences.PLANK.equals(
                getCurrentExerciseId()
        );
    }

    // =====================================
    // CURRENT SET INFORMATION
    // =====================================

    public int getCurrentSetNumber() {

        return finished

                ? 0

                : setIndex + 1;
    }

    public int getTotalSets() {

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        return exercise == null

                ? 0

                : exercise.sets;
    }

    public int getCurrentTarget() {

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        if (exercise == null) {

            return 0;
        }

        if (isMaintenance()) {

            return exercise.getTotalTarget();
        }

        return exercise.getTarget(setIndex);
    }

    // =====================================
    // CURRENT PROGRESS
    // =====================================

    public int getCurrentProgress() {

        if (finished || !isCurrentSessionUser()) {

            return 0;
        }
        if (isMaintenance()) {

            return MaintenanceProgress.getProgress(

                    context,

                    plan,

                    getCurrentExerciseId()
            );
        }

        return progress;
    }

    public int getCurrentRemaining() {

        return Math.max(

                0,

                getCurrentTarget() -

                        getCurrentProgress()
        );
    }

    // =====================================
    // SESSION PROGRESS
    // =====================================

    private int indexForExercise(
            String exerciseId) {

        if (FitnessPreferences.SQUAT
                .equals(exerciseId)) {

            return 0;
        }

        if (FitnessPreferences.PUSHUP
                .equals(exerciseId)) {

            return 1;
        }

        if (FitnessPreferences.PLANK
                .equals(exerciseId)) {

            return 2;
        }

        return -1;
    }

    public int getSessionProgress(
            String exerciseId) {

        int index =
                indexForExercise(exerciseId);

        return index < 0

                ? 0

                : sessionProgress[index];
    }

    public int getSessionSquats() {

        return sessionProgress[0];
    }

    public int getSessionPushups() {

        return sessionProgress[1];
    }

    public int getSessionPlankSeconds() {

        return sessionProgress[2];
    }

    public int getCurrentSessionProgress() {

        return getSessionProgress(
                getCurrentExerciseId()
        );
    }

    // =====================================
    // RECEIVE DETECTOR COUNTS
    // =====================================

    public int acceptDetectorCount(
            int detectorCount) {

        if (finished ||
                isExpired() ||
                detectorCount < 0) {

            return 0;
        }

        if (detectorCount <= lastDetectorCount) {

            return 0;
        }

        int difference =
                detectorCount - lastDetectorCount;

        int remaining =
                getCurrentRemaining();

        int requested = Math.min(

                remaining,

                difference
        );

        if (requested <= 0) {

            return 0;
        }

        int accepted;

        if (isMaintenance()) {

            accepted =
                    MaintenanceProgress
                            .addVerifiedProgress(

                                    context,

                                    plan,

                                    getCurrentExerciseId(),

                                    requested
                            );

        } else {

            accepted = requested;

            progress += accepted;
        }

        if (accepted > 0) {

            sessionProgress[exerciseIndex] +=
                    accepted;

            lastDetectorCount += accepted;
        }

        return accepted;
    }

    // =====================================
    // RESET DETECTOR BASELINE
    // =====================================

    public void resetDetectorBaseline() {

        lastDetectorCount = 0;
    }

    // =====================================
    // CURRENT SET COMPLETION
    // =====================================

    public boolean isCurrentTargetComplete() {

        return !finished &&

                getCurrentTarget() > 0 &&

                getCurrentProgress() >=
                        getCurrentTarget();
    }

    // =====================================
    // MOVE TO NEXT REGULAR SET
    // =====================================

    public boolean finishCurrentSet() {

        if (finished ||
                isExpired() ||
                isMaintenance() ||
                !isCurrentTargetComplete()) {

            return false;
        }

        setIndex++;

        progress = 0;

        lastDetectorCount = 0;

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        if (setIndex >= exercise.sets) {

            exerciseIndex++;

            setIndex = 0;
        }

        if (exerciseIndex >= exercises.length) {

            finished = true;
        }

        return true;
    }

    // =====================================
    // MAINTENANCE STOP BUTTON
    // =====================================

    public boolean stopCurrentExercise() {

        if (finished ||
                !isMaintenance() ||
                isExpired()) {

            return false;
        }

        // Verified progress has already been saved.
        // Move directly to the next exercise.

        exerciseIndex++;

        setIndex = 0;

        progress = 0;

        lastDetectorCount = 0;

        skipCompletedMaintenanceExercises();

        return true;
    }

    // =====================================
    // SKIP COMPLETED MAINTENANCE EXERCISES
    // =====================================

    private void skipCompletedMaintenanceExercises() {

        if (isMaintenance()) {

            while (exerciseIndex < exercises.length &&

                    MaintenanceProgress
                            .isExerciseComplete(

                                    context,

                                    plan,

                                    exercises[exerciseIndex]
                                            .exerciseId
                            )) {

                exerciseIndex++;
            }
        }

        if (exerciseIndex >= exercises.length) {

            finished = true;
        }
    }

    // =====================================
    // END SESSION WITHOUT LOSING
    // SAVED MAINTENANCE PROGRESS
    // =====================================

    public void endMaintenanceSession() {

        if (isMaintenance()) {

            finished = true;
        }
    }

    // =====================================
    // DAILY QUEST COMPLETION
    // =====================================

    public boolean isDailyQuestComplete() {

        if (isExpired()) {

            return false;
        }

        if (isMaintenance()) {

            return MaintenanceProgress.isReady(

                    context,

                    plan
            );
        }

        if (!finished) {

            return false;
        }

        for (int i = 0;
             i < exercises.length;
             i++) {

            if (sessionProgress[i] <
                    exercises[i].getTotalTarget()) {

                return false;
            }
        }

        return true;
    }

    // =====================================
    // CAMERA COUNTER TEXT
    // =====================================

    public String getCounterText() {

        if (finished) {

            return isDailyQuestComplete()

                    ? "Quest complete"

                    : "Session complete";
        }

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        String unit =
                exercise.timed ? " sec" : "";

        if (isMaintenance()) {

            return exercise.getDisplayName()

                    + "\n"

                    + getCurrentProgress()

                    + " / "

                    + getCurrentTarget()

                    + unit

                    + "\nSession: "

                    + getCurrentSessionProgress()

                    + unit;
        }

        return exercise.getDisplayName()

                + " · Set "

                + getCurrentSetNumber()

                + "/"

                + getTotalSets()

                + "\n"

                + getCurrentProgress()

                + " / "

                + getCurrentTarget()

                + unit;
    }

    // =====================================
    // NEXT EXERCISE LABEL
    // =====================================

    public String getNextExerciseLabel() {

        if (finished) {

            return "Workout complete";
        }

        if (isMaintenance()) {

            return currentExercise()
                    .getDisplayName();
        }

        return currentExercise()
                .getDisplayName()

                + " · Set "

                + getCurrentSetNumber()

                + "/"

                + getTotalSets();
    }

    // =====================================
    // WORKOUT SUMMARY
    // =====================================

    public String getSummaryText() {
        if (!isCurrentSessionUser()) {

            return "";
        }

        StringBuilder summary =
                new StringBuilder();

        for (int i = 0;
             i < exercises.length;
             i++) {

            WorkoutPlanManager.ExercisePlan exercise =
                    exercises[i];

            String unit =
                    exercise.timed ? " sec" : " reps";

            int dailyProgress =
                    isMaintenance()

                            ? MaintenanceProgress
                              .getProgress(

                                      context,

                                      plan,

                                      exercise.exerciseId
                              )

                            : sessionProgress[i];

            if (i > 0) {

                summary.append("\n\n");
            }

            summary.append(
                    exercise.getDisplayName()
            );

            summary.append("\n");

            summary.append(dailyProgress)

                    .append(" / ")

                    .append(
                            exercise.getTotalTarget()
                    )

                    .append(unit);

            if (isMaintenance()) {

                summary.append("\nThis session: +")

                        .append(sessionProgress[i])

                        .append(unit);
            }
        }

        return summary.toString();
    }
}