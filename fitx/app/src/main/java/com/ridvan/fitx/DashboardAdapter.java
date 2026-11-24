package com.ridvan.fitx;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;


import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.RecyclerView;

import java.text.NumberFormat;
import androidx.lifecycle.LifecycleEventObserver;

public class DashboardAdapter extends RecyclerView.Adapter<
        DashboardAdapter.DashboardViewHolder> {

    private final Context context;
    private final ActivityStepTracker stepTracker;

    private RecyclerView attachedRecyclerView;

    private static final int CARD_MARGIN_DP = 10;
    private static final int CARD_COUNT = 2;


    public DashboardAdapter(Context context) {

        this.context = context;

        this.stepTracker = new ActivityStepTracker(context);

        if (context instanceof LifecycleOwner) {

            LifecycleOwner owner = (LifecycleOwner) context;

            owner.getLifecycle().addObserver(
                    new LifecycleEventObserver() {

                        @Override
                        public void onStateChanged(
                                @NonNull LifecycleOwner source,
                                @NonNull Lifecycle.Event event
                        ) {

                            if (event == Lifecycle.Event.ON_RESUME) {

                                stepTracker.start(
                                        DashboardAdapter.this::refreshActivityCard
                                );

                                refreshActivityCard();

                            } else if (
                                    event == Lifecycle.Event.ON_PAUSE
                                            || event == Lifecycle.Event.ON_DESTROY
                            ) {

                                stepTracker.stop();
                            }
                        }
                    }
            );
        }
    }


    private int dpToPx(int dp) {

        float density = context.getResources()
                .getDisplayMetrics()
                .density;

        return Math.round(dp * density);
    }

    @Override
    public void onAttachedToRecyclerView(
            @NonNull RecyclerView recyclerView
    ) {

        super.onAttachedToRecyclerView(recyclerView);

        attachedRecyclerView = recyclerView;

        if (context instanceof LifecycleOwner) {

            LifecycleOwner owner = (LifecycleOwner) context;

            if (owner.getLifecycle().getCurrentState()
                    .isAtLeast(Lifecycle.State.RESUMED)) {

                stepTracker.start(
                        this::refreshActivityCard
                );
            }
        }
    }

    @Override
    public void onDetachedFromRecyclerView(
            @NonNull RecyclerView recyclerView
    ) {

        stepTracker.stop();
        attachedRecyclerView = null;

        super.onDetachedFromRecyclerView(recyclerView);
    }

    private void refreshActivityCard() {

        RecyclerView recyclerView = attachedRecyclerView;

        if (recyclerView != null) {

            recyclerView.post(() -> {

                if (attachedRecyclerView != null) {
                    notifyItemChanged(0);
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
            int viewType
    ) {

        int layoutId;

        if (viewType == 0) {

            layoutId = R.layout.card_activity_stats;

        } else {

            layoutId = R.layout.card_freestyle;
        }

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

        int availableDp = Math.round(
                availableWidth / density
        );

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
    // BIND CARDS
    // =====================================

    @Override
    public void onBindViewHolder(
            @NonNull DashboardViewHolder holder,
            int position
    ) {

        if (position == 0) {

            bindActivityStats(holder.itemView);

        } else {

            bindFreestyle(holder.itemView);
        }
    }

    // =====================================
    // ACTIVITY STATS
    // =====================================

    private void bindActivityStats(View card) {

        int totalXp =
                DailyQuestProgress.getTotalXp(context);

        int maxStreak =
                DailyQuestProgress.getMaxStreak(context);

        setText(
                card,
                R.id.xpEarnedStat,
                totalXp + " XP"
        );

        setText(
                card,
                R.id.maxStreakStat,
                maxStreak + " days"
        );

        if (stepTracker.hasSensor()
                && stepTracker.hasPermission()
                && stepTracker.hasTodaySample()) {

            long steps = stepTracker.getTodaySteps();

            setText(
                    card,
                    R.id.dailyStepsStat,
                    NumberFormat.getIntegerInstance()
                            .format(steps)
            );

            setText(
                    card,
                    R.id.caloriesStat,
                    String.valueOf(
                            ActivityStepTracker.estimateCalories(
                                    steps
                            )
                    )
            );

        } else {

            setText(card, R.id.dailyStepsStat, "—");
            setText(card, R.id.caloriesStat, "—");
        }

        View showMore =
                card.findViewById(
                        R.id.activityShowMoreButton
                );

        if (showMore != null) {

            showMore.setOnClickListener(view -> {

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

        setText(
                card,
                R.id.maxPushupsStat,
                String.valueOf(
                        FreestyleRecords.getBest(
                                context,
                                FreestyleRecords.PUSHUPS
                        )
                )
        );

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

        View startButton =
                card.findViewById(
                        R.id.startFreestyleButton
                );

        if (startButton != null) {

            startButton.setOnClickListener(view -> {

                if (context instanceof AppCompatActivity) {

                    AppCompatActivity activity =
                            (AppCompatActivity) context;

                    if (activity.getSupportFragmentManager()
                            .findFragmentByTag(
                                    "fitx_freestyle"
                            ) == null) {

                        new FreestyleDialog().show(
                                activity.getSupportFragmentManager(),
                                "fitx_freestyle"
                        );
                    }
                }
            });
        }
    }

    private void setText(
            View card,
            int viewId,
            String value
    ) {

        TextView textView =
                card.findViewById(viewId);

        if (textView != null) {
            textView.setText(value);
        }
    }

    @Override
    public int getItemViewType(int position) {
        return position;
    }

    @Override
    public int getItemCount() {
        return CARD_COUNT;
    }

    static class DashboardViewHolder
            extends RecyclerView.ViewHolder {

        DashboardViewHolder(
                @NonNull View itemView
        ) {

            super(itemView);
        }
    }
}
