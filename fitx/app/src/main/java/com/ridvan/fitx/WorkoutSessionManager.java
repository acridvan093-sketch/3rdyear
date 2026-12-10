package com.ridvan.fitx;

import android.content.Context;
import android.os.SystemClock;

public final class WorkoutSessionManager {

    private final Context context;

    private final String sessionUserUid;

    private final WorkoutPlanManager.DailyPlan plan;

    private final WorkoutPlanManager.ExercisePlan[]
            exercises;

    // WORKOUT POSITION

    private int exerciseIndex = 0;

    private int setIndex = 0;

    private int progress = 0;

    private int lastDetectorCount = 0;

    private final int[] sessionProgress =
            new int[3];

    private boolean finished = false;

    // SESSION TIMING

    private final long sessionStartTimeMillis;

    private final long sessionStartElapsedMillis;

    private final boolean startedWithinWorkoutWindow;

    private static final long MAX_CLOCK_DIFFERENCE =
            TimeSecurityManager.MAX_CLOCK_DIFFERENCE;

    private volatile boolean clockManipulationDetected =
            false;

    // CONSTRUCTOR

    public WorkoutSessionManager(
            Context context,
            WorkoutPlanManager.DailyPlan plan) {

        this.context =
                context.getApplicationContext();

        this.sessionUserUid =
                UserStorage.getCurrentUserId();

        if (!isCurrentSessionUser()) {

            throw new IllegalStateException(
                    "No active verified workout account"
            );
        }

        if (!TimeSecurityManager.canEarnRewards(
                this.context
        )) {

            throw new IllegalStateException(
                    TimeSecurityManager.getStatusMessage(
                            this.context
                    )
            );
        }

        if (plan == null

                || !plan.canStart()

                || !plan.isCurrentCycle(this.context)) {

            throw new IllegalArgumentException(
                    "Invalid or expired workout plan"
            );
        }

        if (!WorkoutPlanManager.isActivePlan(
                this.context,
                plan
        )) {

            throw new IllegalArgumentException(
                    "Workout plan has not been started"
            );
        }

        if (DailyQuestProgress.isCompletedToday(
                this.context
        )) {

            throw new IllegalStateException(
                    "Current Daily Quest is complete"
            );
        }

        this.plan = plan;

        this.exercises =
                plan.getExercises();

        this.sessionStartTimeMillis =
                System.currentTimeMillis();

        this.sessionStartElapsedMillis =
                SystemClock.elapsedRealtime();

        this.startedWithinWorkoutWindow =

                plan.maintenance

                        || DailyGoalsPreferences
                        .isWithinWorkoutWindow(
                                this.context,
                                sessionStartTimeMillis
                        );

        if (isExpired()) {

            throw new IllegalStateException(
                    getExpirationReason()
            );
        }

        skipCompletedMaintenanceExercises();
    }

    // SESSION ACCOUNT VALIDATION

    public boolean isCurrentSessionUser() {

        return AccountDeletionState.isAccountActive(
                context,
                sessionUserUid
        );
    }

    public String getSessionUserUid() {

        return sessionUserUid;
    }

    // WORKOUT INFORMATION

    public WorkoutPlanManager.DailyPlan getPlan() {

        return plan;
    }

    public long getSessionStartTimeMillis() {

        return sessionStartTimeMillis;
    }

    public long getSessionStartElapsedMillis() {

        return sessionStartElapsedMillis;
    }

    public boolean startedWithinWorkoutWindow() {

        return startedWithinWorkoutWindow;
    }

    public int getExpectedQuestXp() {

        return startedWithinWorkoutWindow

                ? DailyGoalsPreferences.ON_TIME_XP

                : DailyGoalsPreferences.OUTSIDE_WINDOW_XP;
    }

    // MONOTONIC TIME VALIDATION

    public long getSessionElapsedMillis() {

        return Math.max(
                0L,
                SystemClock.elapsedRealtime()
                        - sessionStartElapsedMillis
        );
    }

    public long getExpectedCurrentTimeMillis() {

        return sessionStartTimeMillis
                + getSessionElapsedMillis();
    }

    public long getClockDifferenceMillis() {

        return System.currentTimeMillis()
                - getExpectedCurrentTimeMillis();
    }

    public boolean hasClockManipulationDetected() {

        if (clockManipulationDetected) {

            return true;
        }

        long currentElapsed =
                SystemClock.elapsedRealtime();

        if (currentElapsed <
                sessionStartElapsedMillis) {

            clockManipulationDetected = true;

            return true;
        }

        long difference =
                getClockDifferenceMillis();

        if (difference > MAX_CLOCK_DIFFERENCE

                || difference < -MAX_CLOCK_DIFFERENCE) {

            clockManipulationDetected = true;
        }

        return clockManipulationDetected;
    }

    // SESSION EXPIRATION

    public boolean isMaintenance() {

        return plan.maintenance;
    }

    public boolean isExpired() {

        if (!isCurrentSessionUser()) {

            return true;
        }

        if (hasClockManipulationDetected()) {

            return true;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return true;
        }

        return !plan.isCurrentCycle(context);
    }

    public boolean isFinished() {

        return finished;
    }

    // CURRENT EXERCISE

    public WorkoutPlanManager.ExercisePlan
    currentExercise() {

        if (finished

                || exerciseIndex >= exercises.length) {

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

        return exercise != null

                && exercise.variation ==

                WorkoutPlanManager
                        .Variation.KNEE_PUSHUPS;
    }

    public boolean isPlank() {

        return FitnessPreferences.PLANK.equals(
                getCurrentExerciseId()
        );
    }

    // CURRENT SET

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

    // CURRENT PROGRESS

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
                getCurrentTarget()
                        - getCurrentProgress()
        );
    }

    // SESSION PROGRESS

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

    // RECEIVE DETECTOR COUNTS

    public int acceptDetectorCount(
            int detectorCount) {

        if (finished

                || isExpired()

                || detectorCount < 0) {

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

    public void resetDetectorBaseline() {

        lastDetectorCount = 0;
    }

    // TARGET COMPLETION

    public boolean isCurrentTargetComplete() {

        return !finished

                && !isExpired()

                && getCurrentTarget() > 0

                && getCurrentProgress()
                >= getCurrentTarget();
    }

    // REGULAR SET TRANSITION

    public boolean finishCurrentSet() {

        if (finished

                || isExpired()

                || isMaintenance()

                || !isCurrentTargetComplete()) {

            return false;
        }

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        if (exercise == null) {

            return false;
        }

        setIndex++;

        progress = 0;

        lastDetectorCount = 0;

        if (setIndex >= exercise.sets) {

            exerciseIndex++;

            setIndex = 0;
        }

        if (exerciseIndex >= exercises.length) {

            finished = true;
        }

        return true;
    }

    // MAINTENANCE EXERCISE TRANSITION

    public boolean stopCurrentExercise() {

        if (finished

                || !isMaintenance()

                || isExpired()) {

            return false;
        }

        exerciseIndex++;

        setIndex = 0;

        progress = 0;

        lastDetectorCount = 0;

        skipCompletedMaintenanceExercises();

        return true;
    }

    private void skipCompletedMaintenanceExercises() {

        if (isMaintenance()) {

            while (exerciseIndex < exercises.length

                    && MaintenanceProgress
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

    public void endMaintenanceSession() {

        if (isMaintenance()) {

            finished = true;
        }
    }

    // DAILY QUEST COMPLETION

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

            if (sessionProgress[i]
                    < exercises[i].getTotalTarget()) {

                return false;
            }
        }

        return true;
    }

    // EXPIRATION MESSAGE

    public String getExpirationReason() {

        if (!isCurrentSessionUser()) {

            return "Your workout account is no longer active.";
        }

        if (hasClockManipulationDetected()) {

            return "A device time change was detected. "
                    + "Restore the correct time "
                    + "and restart your workout.";
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        context
                );

        if (status != TimeSecurityManager.Status.VALID) {

            return TimeSecurityManager
                    .getStatusMessage(status);
        }

        if (!plan.isCurrentCycle(context)) {

            return "Your Daily Quest cycle has ended.";
        }

        return "";
    }

    // CAMERA COUNTER TEXT

    public String getCounterText() {

        if (isExpired()) {

            return getExpirationReason();
        }

        if (finished) {

            return isDailyQuestComplete()

                    ? "Quest complete"

                    : "Session complete";
        }

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        if (exercise == null) {

            return "";
        }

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

    // NEXT EXERCISE LABEL

    public String getNextExerciseLabel() {

        if (isExpired()) {

            return getExpirationReason();
        }

        if (finished) {

            return "Workout complete";
        }

        WorkoutPlanManager.ExercisePlan exercise =
                currentExercise();

        if (exercise == null) {

            return "";
        }

        if (isMaintenance()) {

            return exercise.getDisplayName();
        }

        return exercise.getDisplayName()

                + " · Set "

                + getCurrentSetNumber()

                + "/"

                + getTotalSets();
    }

    // WORKOUT SUMMARY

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
                    exercise.timed

                            ? " sec"

                            : " reps";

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