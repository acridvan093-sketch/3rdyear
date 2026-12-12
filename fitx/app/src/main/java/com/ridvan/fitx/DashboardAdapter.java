    package com.ridvan.fitx;

    import android.content.Context;
    import android.content.Intent;

    import android.view.View;

    import android.widget.TextView;
    import android.widget.Toast;

    import androidx.annotation.NonNull;
    import androidx.appcompat.app.AppCompatActivity;
    import androidx.lifecycle.Lifecycle;
    import androidx.lifecycle.LifecycleOwner;
    import androidx.lifecycle.LifecycleEventObserver;

    import java.text.NumberFormat;

    public class DashboardAdapter {
        private final Context context;

        private final ActivityStepTracker stepTracker;

        private final String dashboardUserUid;

        private View activityCard;
        private View freestyleCard;

        private LifecycleOwner lifecycleOwner;

        private final Runnable activityUpdateListener =
                this::refreshActivityCard;

        private boolean observingActivity = false;



        // =====================================
        // DASHBOARD LIFECYCLE OBSERVER
        // =====================================

        private final LifecycleEventObserver lifecycleObserver =
                new LifecycleEventObserver() {

                    @Override
                    public void onStateChanged(
                            @NonNull LifecycleOwner source,
                            @NonNull Lifecycle.Event event) {

                        if (event == Lifecycle.Event.ON_RESUME) {

                            if (!isCurrentDashboardUser()) {

                                stopActivityUpdates();

                                refreshDashboardCards();

                                return;
                            }

                            if (activityCard != null) {

                                startActivityUpdates();

                                StepTrackingManager.start(context);
                            }

                            refreshDashboardCards();

                        } else if (
                                event == Lifecycle.Event.ON_PAUSE

                                        || event ==
                                        Lifecycle.Event.ON_DESTROY) {

                            stopActivityUpdates();
                        }
                    }
                };

        // =====================================
        // INITIALIZATION
        // =====================================

        public DashboardAdapter(Context context) {

            this.context = context;

            this.dashboardUserUid =
                    UserStorage.hasAuthenticatedUser()

                            ? UserStorage.getCurrentUserId()

                            : null;

            this.stepTracker =
                    new ActivityStepTracker(context);

            if (context instanceof LifecycleOwner) {

                lifecycleOwner = (LifecycleOwner) context;
            }
        }

        // =====================================
        // ACCOUNT OWNERSHIP
        // =====================================

        private boolean isCurrentDashboardUser() {

            return dashboardUserUid != null

                    && AccountDeletionState.isAccountActive(

                    context,

                    dashboardUserUid
            );
        }

        // =====================================
        // DEVICE TIME VALIDATION
        // =====================================

        private boolean hasValidDeviceTime() {

            return isCurrentDashboardUser()

                    && TimeSecurityManager.canEarnRewards(
                    context
            );
        }

        // =====================================
        // ATTACH DESIGN 4 DASHBOARD
        // =====================================

        public void attach(
                View activityCard,
                View freestyleCard) {

            detach();

            this.activityCard = activityCard;
            this.freestyleCard = freestyleCard;

            if (lifecycleOwner != null) {

                lifecycleOwner.getLifecycle()
                        .addObserver(lifecycleObserver);
            }

            refreshDashboardCards();
        }

        // =====================================
        // RELEASE DASHBOARD
        // =====================================

        public void detach() {

            stopActivityUpdates();

            if (lifecycleOwner != null) {

                lifecycleOwner.getLifecycle()
                        .removeObserver(lifecycleObserver);
            }

            activityCard = null;
            freestyleCard = null;
        }

        // =====================================
        // OBSERVE ACTIVITY DATA
        // =====================================

        private void startActivityUpdates() {

            if (observingActivity

                    || !isCurrentDashboardUser()) {

                return;
            }

            observingActivity = true;

            StepTrackingManager.addActivityListener(
                    activityUpdateListener
            );
        }

        // =====================================
        // STOP DASHBOARD UPDATES
        // =====================================

        private void stopActivityUpdates() {

            observingActivity = false;

            StepTrackingManager.removeActivityListener(
                    activityUpdateListener
            );
        }

        // =====================================
        // REFRESH ACTIVITY STATISTICS CARD
        // =====================================

        private void refreshActivityCard() {

            View card = activityCard;

            if (card == null
                    || !observingActivity
                    || !isCurrentDashboardUser()
                    || !stepTracker.isCurrentTrackerUser()) {

                return;
            }

            card.post(() -> {

                if (observingActivity
                        && activityCard == card
                        && isCurrentDashboardUser()
                        && stepTracker.isCurrentTrackerUser()) {

                    bindActivityStats(card);

                    if (!isCurrentDashboardUser()) {

                        clearUnavailableCard(card, 0);
                    }
                }
            });
        }

        // =====================================
        // REFRESH DASHBOARD CARDS
        // =====================================

        public void refreshDashboardCards() {

            View stats = activityCard;
            View freestyle = freestyleCard;

            if (stats == null || freestyle == null) {

                return;
            }

            stats.post(() -> {

                if (activityCard != stats
                        || freestyleCard != freestyle) {

                    return;
                }

                if (isCurrentDashboardUser()) {

                    bindActivityStats(stats);
                    bindFreestyle(freestyle);
                }

                if (!isCurrentDashboardUser()) {

                    clearUnavailableCard(stats, 0);
                    clearUnavailableCard(freestyle, 1);
                }
            });
        }

        // =====================================
        // CLEAR UNAVAILABLE ACCOUNT DATA
        // =====================================

        private void clearUnavailableCard(
                View card,
                int position) {

            if (position == 0) {

                setText(card, R.id.dailyStepsStat, "—");
                setText(card, R.id.caloriesStat, "—");
                setText(card, R.id.dailyDistanceStat, "—");

                View calorieView =
                        card.findViewById(R.id.caloriesStat);

                if (calorieView != null) {

                    calorieView.setContentDescription(
                            "Calorie data unavailable"
                    );
                }

                card.setEnabled(false);
                card.setClickable(false);
                card.setOnClickListener(null);

            } else {

                setText(
                        card,
                        R.id.freestylePushupLabel,
                        "Push-ups"
                );

                setText(
                        card,
                        R.id.maxPushupsStat,
                        "—"
                );

                setText(
                        card,
                        R.id.maxSquatsStat,
                        "—"
                );

                setText(
                        card,
                        R.id.maxPlankStat,
                        "—"
                );

                View startButton =
                        card.findViewById(
                                R.id.startFreestyleButton
                        );

                if (startButton != null) {

                    startButton.setEnabled(false);

                    startButton.setAlpha(0.5f);

                    startButton.setOnClickListener(null);
                }
            }
        }

        // =====================================
        // ACTIVITY STATISTICS
        // =====================================

        private void bindActivityStats(View card) {

            if (!isCurrentDashboardUser()) {

                clearUnavailableCard(card, 0);

                return;
            }

            boolean validTime =
                    hasValidDeviceTime();

            // =====================================
            // DAILY STEP STATISTICS
            // =====================================

            boolean hasStepData =

                    validTime

                            && stepTracker.isCurrentTrackerUser()

                            && stepTracker.hasTodaySample();

            if (hasStepData) {

                setText(

                        card,

                        R.id.dailyStepsStat,

                        NumberFormat.getIntegerInstance()
                                .format(
                                        stepTracker.getTodaySteps()
                                )
                );

            } else {

                setText(

                        card,

                        R.id.dailyStepsStat,

                        "—"
                );
            }
            setText(
                    card,
                    R.id.dailyDistanceStat,
                    hasStepData
                            ? String.format(
                            java.util.Locale.getDefault(),
                            "%.2f km",
                            ActivityStepTracker.estimateDistanceKm(
                                    stepTracker.getTodaySteps()
                            )
                    )
                            : "—"
            );

            // =====================================
            // CENTRALIZED ACTIVE CALORIES
            // =====================================

            boolean hasCalorieData = false;

            ActivityCaloriesManager.DailyCalories calories =
                    null;

            if (validTime

                    && isCurrentDashboardUser()

                    && stepTracker.isCurrentTrackerUser()) {

                calories =
                        ActivityCaloriesManager.getTodayCalories(

                                context,

                                stepTracker
                        );

                hasCalorieData =
                        ActivityCaloriesManager.hasTodayCalorieData(

                                context,

                                stepTracker
                        );
            }

            if (hasCalorieData && calories != null) {

                setText(

                        card,

                        R.id.caloriesStat,

                        NumberFormat.getIntegerInstance()
                                .format(

                                        calories
                                                .getRoundedTotalCalories()
                                )
                );

            } else {

                setText(

                        card,

                        R.id.caloriesStat,

                        "—"
                );
            }

            // =====================================
            // CALORIE ACCESSIBILITY INFORMATION
            // =====================================

            View calorieView =
                    card.findViewById(R.id.caloriesStat);

            if (calorieView != null) {

                if (hasCalorieData && calories != null) {

                    calorieView.setContentDescription(

                            "Estimated active calories: "

                                    + calories
                                    .getRoundedTotalCalories()

                                    + " kilocalories"
                    );

                } else {

                    calorieView.setContentDescription(

                            validTime

                                    ? "Calorie data unavailable"

                                    : "Calorie display temporarily "
                                      + "restricted due to device time"
                    );
                }
            }

            // =====================================
            // ACTIVITY DETAILS NAVIGATION
            // =====================================

            card.setEnabled(true);
            card.setClickable(true);
            card.setFocusable(true);

            card.setOnClickListener(view -> {

                if (!isCurrentDashboardUser()) {

                    refreshDashboardCards();
                    return;
                }

                if (!hasValidDeviceTime()) {

                    showTimeSecurityMessage();
                    refreshDashboardCards();
                    return;
                }

                Intent intent = new Intent(
                        context,
                        ActivityDetailsActivity.class
                );

                context.startActivity(intent);
            });
        }

        // =====================================
        // FREESTYLE RECORDS
        // =====================================

        private void bindFreestyle(View card) {

            if (!isCurrentDashboardUser()) {

                clearUnavailableCard(card, 1);

                return;
            }

            boolean validTime =
                    hasValidDeviceTime();

            // =====================================
            // ASSIGNED PUSH-UP VARIATION
            // =====================================

            if (validTime) {

                String assignedPushupId =
                        FreestyleRecords.getAssignedPushupId(
                                context
                        );

                String assignedPushupName =
                        FreestyleRecords.getExerciseName(
                                assignedPushupId
                        );

                setText(

                        card,

                        R.id.freestylePushupLabel,

                        assignedPushupName
                );

                setText(

                        card,

                        R.id.maxPushupsStat,

                        String.valueOf(

                                FreestyleRecords.getBest(

                                        context,

                                        assignedPushupId
                                )
                        )
                );

            } else {

                // Avoid evaluating a new assigned
                // workout variation using invalid time.

                setText(

                        card,

                        R.id.freestylePushupLabel,

                        "Push-ups"
                );

                setText(

                        card,

                        R.id.maxPushupsStat,

                        "—"
                );
            }

            // =====================================
            // SQUAT PERSONAL BEST
            // =====================================

            setText(

                    card,

                    R.id.maxSquatsStat,

                    String.valueOf(

                            FreestyleRecords.getBest(

                                    context,

                                    FreestyleRecords.SQUATS
                            )
                    )
            );

            // =====================================
            // PLANK PERSONAL BEST
            // =====================================

            setText(

                    card,

                    R.id.maxPlankStat,

                    String.valueOf(

                            FreestyleRecords.getBest(

                                    context,

                                    FreestyleRecords.PLANK
                            )
                    )
            );

            // =====================================
            // FREESTYLE START BUTTON
            // =====================================

            View startButton =
                    card.findViewById(
                            R.id.startFreestyleButton
                    );

            if (startButton != null) {

                startButton.setEnabled(true);

                startButton.setAlpha(

                        validTime ? 1f : 0.5f
                );

                startButton.setContentDescription(

                        validTime

                                ? "Start Freestyle workout"

                                : "Freestyle temporarily restricted "
                                  + "due to device time"
                );

                startButton.setOnClickListener(view -> {

                    // Revalidate account ownership
                    // before launching Freestyle.

                    if (!isCurrentDashboardUser()) {

                        refreshDashboardCards();

                        return;
                    }

                    // Revalidate actual device time.
                    // Never rely on the earlier UI state.

                    if (!hasValidDeviceTime()) {

                        showTimeSecurityMessage();

                        refreshDashboardCards();

                        return;
                    }

                    if (context instanceof AppCompatActivity) {

                        AppCompatActivity activity =
                                (AppCompatActivity) context;

                        if (activity.isFinishing()

                                || activity.isDestroyed()

                                || activity
                                .getSupportFragmentManager()
                                .isStateSaved()) {

                            return;
                        }

                        if (activity.getSupportFragmentManager()

                                .findFragmentByTag(

                                        "fitx_freestyle"

                                ) == null) {

                            new FreestyleDialog().show(

                                    activity
                                            .getSupportFragmentManager(),

                                    "fitx_freestyle"
                            );
                        }
                    }
                });
            }
        }

        // =====================================
        // DEVICE TIME WARNING
        // =====================================

        private void showTimeSecurityMessage() {

            if (!isCurrentDashboardUser()) {

                return;
            }

            TimeSecurityManager.Status status =
                    TimeSecurityManager.validateTime(
                            context
                    );

            if (status == TimeSecurityManager.Status.VALID) {

                return;
            }

            Toast.makeText(

                    context,

                    TimeSecurityManager.getStatusMessage(
                            status
                    ),

                    Toast.LENGTH_LONG

            ).show();
        }

        // =====================================
        // SAFE TEXT BINDING
        // =====================================

        private void setText(
                View card,
                int viewId,
                String value) {

            TextView textView =
                    card.findViewById(viewId);

            if (textView != null) {

                textView.setText(value);
            }
        }




    }