package com.ridvan.fitx;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.recyclerview.widget.RecyclerView;

import java.text.NumberFormat;

public class DashboardAdapter extends RecyclerView.Adapter<
        DashboardAdapter.DashboardViewHolder> {

    private final Context context;

    private final ActivityStepTracker stepTracker;

    private final String dashboardUserUid;

    private RecyclerView attachedRecyclerView;

    private LifecycleOwner lifecycleOwner;

    private final Runnable activityUpdateListener =
            this::refreshActivityCard;

    private boolean observingActivity = false;

    private static final int CARD_MARGIN_DP = 10;

    private static final int CARD_COUNT = 2;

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

                        if (attachedRecyclerView != null) {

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

    private int dpToPx(int dp) {

        float density = context.getResources()
                .getDisplayMetrics()
                .density;

        return Math.round(dp * density);
    }

    // =====================================
    // RECYCLER VIEW LIFECYCLE
    // =====================================

    @Override
    public void onAttachedToRecyclerView(
            @NonNull RecyclerView recyclerView) {

        super.onAttachedToRecyclerView(recyclerView);

        attachedRecyclerView = recyclerView;

        if (lifecycleOwner != null) {

            lifecycleOwner.getLifecycle()
                    .addObserver(lifecycleObserver);

            if (lifecycleOwner.getLifecycle()
                    .getCurrentState()
                    .isAtLeast(Lifecycle.State.RESUMED)

                    && isCurrentDashboardUser()) {

                startActivityUpdates();

                StepTrackingManager.start(context);
            }
        }

        refreshDashboardCards();
    }

    @Override
    public void onDetachedFromRecyclerView(
            @NonNull RecyclerView recyclerView) {

        stopActivityUpdates();

        if (lifecycleOwner != null) {

            lifecycleOwner.getLifecycle()
                    .removeObserver(lifecycleObserver);
        }

        attachedRecyclerView = null;

        super.onDetachedFromRecyclerView(recyclerView);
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

        if (!observingActivity

                || !isCurrentDashboardUser()

                || !stepTracker.isCurrentTrackerUser()) {

            return;
        }

        RecyclerView recyclerView =
                attachedRecyclerView;

        if (recyclerView != null) {

            recyclerView.post(() -> {

                if (observingActivity

                        && attachedRecyclerView == recyclerView

                        && isCurrentDashboardUser()

                        && stepTracker.isCurrentTrackerUser()) {

                    notifyItemChanged(0);
                }
            });
        }
    }

    // =====================================
    // REFRESH ALL DASHBOARD CARDS
    // =====================================

    private void refreshDashboardCards() {

        RecyclerView recyclerView =
                attachedRecyclerView;

        if (recyclerView != null) {

            recyclerView.post(() -> {

                if (attachedRecyclerView == recyclerView) {

                    notifyItemRangeChanged(
                            0,
                            CARD_COUNT
                    );
                }
            });
        }
    }

    // =====================================
    // CREATE CARDS
    // =====================================

    @NonNull
    @Override
    public DashboardViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        int layoutId =

                viewType == 0

                        ? R.layout.card_activity_stats

                        : R.layout.card_freestyle;

        View card = LayoutInflater
                .from(parent.getContext())
                .inflate(layoutId, parent, false);

        int availableWidth =
                parent.getMeasuredWidth()
                        - parent.getPaddingLeft()
                        - parent.getPaddingRight();

        if (availableWidth <= 0) {

            availableWidth =
                    context.getResources()
                            .getDisplayMetrics()
                            .widthPixels
                            - dpToPx(40);
        }

        int margin = dpToPx(CARD_MARGIN_DP);

        float density = context.getResources()
                .getDisplayMetrics()
                .density;

        int availableDp =
                Math.round(availableWidth / density);

        int cardWidth;

        if (availableDp >= 600) {

            cardWidth =
                    (availableWidth / 2)
                            - (2 * margin);

        } else {

            cardWidth =
                    Math.round(availableWidth * 0.88f)
                            - (2 * margin);
        }

        cardWidth = Math.max(

                dpToPx(150),

                cardWidth
        );

        RecyclerView.LayoutParams params =
                new RecyclerView.LayoutParams(

                        cardWidth,

                        ViewGroup.LayoutParams.MATCH_PARENT
                );

        params.setMargins(
                margin,
                0,
                margin,
                0
        );

        card.setLayoutParams(params);

        return new DashboardViewHolder(card);
    }

    // =====================================
    // BIND DASHBOARD CARDS
    // =====================================

    @Override
    public void onBindViewHolder(
            @NonNull DashboardViewHolder holder,
            int position) {

        if (!isCurrentDashboardUser()) {

            clearUnavailableCard(

                    holder.itemView,

                    position
            );

            return;
        }

        if (position == 0) {

            bindActivityStats(holder.itemView);

        } else {

            bindFreestyle(holder.itemView);
        }

        // Prevent old account information from
        // remaining visible after an account change.

        if (!isCurrentDashboardUser()) {

            clearUnavailableCard(

                    holder.itemView,

                    position
            );
        }
    }

    // =====================================
    // CLEAR UNAVAILABLE ACCOUNT DATA
    // =====================================

    private void clearUnavailableCard(
            View card,
            int position) {

        if (position == 0) {

            setText(
                    card,
                    R.id.xpEarnedStat,
                    "—"
            );

            setText(
                    card,
                    R.id.maxStreakStat,
                    "—"
            );

            setText(
                    card,
                    R.id.dailyStepsStat,
                    "—"
            );

            setText(
                    card,
                    R.id.caloriesStat,
                    "—"
            );

            View calorieView =
                    card.findViewById(R.id.caloriesStat);

            if (calorieView != null) {

                calorieView.setContentDescription(
                        "Calorie data unavailable"
                );
            }

            View showMore =
                    card.findViewById(
                            R.id.activityShowMoreButton
                    );

            if (showMore != null) {

                showMore.setEnabled(false);

                showMore.setOnClickListener(null);
            }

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

        // Lifetime XP remains visible even
        // during temporary clock restrictions.

        int totalXp =
                DailyQuestProgress.getTotalXp(context);

        setText(

                card,

                R.id.xpEarnedStat,

                totalXp + " XP"
        );

        // Avoid evaluating time-dependent streak
        // information while the clock is invalid.

        boolean validTime =
                hasValidDeviceTime();

        if (validTime) {

            int maxStreak =
                    DailyQuestProgress.getMaxStreak(
                            context
                    );

            setText(

                    card,

                    R.id.maxStreakStat,

                    maxStreak + " days"
            );

        } else {

            setText(

                    card,

                    R.id.maxStreakStat,

                    "—"
            );
        }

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

        View showMore =
                card.findViewById(
                        R.id.activityShowMoreButton
                );

        if (showMore != null) {

            showMore.setEnabled(true);

            showMore.setOnClickListener(view -> {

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

    // =====================================
    // RECYCLER VIEW CONFIGURATION
    // =====================================

    @Override
    public int getItemViewType(int position) {

        return position;
    }

    @Override
    public int getItemCount() {

        return CARD_COUNT;
    }

    // =====================================
    // VIEW HOLDER
    // =====================================

    static class DashboardViewHolder
            extends RecyclerView.ViewHolder {

        DashboardViewHolder(
                @NonNull View itemView) {

            super(itemView);
        }
    }
}