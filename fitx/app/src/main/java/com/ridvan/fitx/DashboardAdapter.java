
package com.ridvan.fitx;

import android.content.Context;
import android.widget.TextView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

public class DashboardAdapter
        extends RecyclerView.Adapter<
        DashboardAdapter.DashboardViewHolder> {

    private final Context context;

    private static final int CARD_MARGIN_DP = 10;
    private static final int CARD_COUNT = 2;

    public DashboardAdapter(Context context) {

        this.context = context;
    }

    private int dpToPx(int dp) {

        float density =
                context.getResources()
                        .getDisplayMetrics().density;

        return Math.round(dp * density);
    }

    // =====================================
    // CREATE DASHBOARD CARDS
    // =====================================

    @NonNull
    @Override
    public DashboardViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        int layoutId;

        if (viewType == 0) {

            layoutId = R.layout.card_activity_stats;

        } else {

            layoutId = R.layout.card_freestyle;
        }

        View card = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        layoutId,
                        parent,
                        false
                );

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

        float density =
                context.getResources()
                        .getDisplayMetrics().density;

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
    // BIND CARD VALUES
    // =====================================

    @Override
    public void onBindViewHolder(
            @NonNull DashboardViewHolder holder,
            int position) {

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

        // Step tracking and calorie estimation
        // are not implemented yet.
        setText(
                card,
                R.id.dailyStepsStat,
                "0"
        );

        setText(
                card,
                R.id.caloriesStat,
                "0"
        );
    }

    // =====================================
    // FREESTYLE PERSONAL RECORDS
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

        // Open Freestyle exercise selection.
        View startButton =
                card.findViewById(
                        R.id.startFreestyleButton
                );

        if (startButton != null) {

            startButton.setOnClickListener(view -> {

                if (context instanceof AppCompatActivity) {

                    AppCompatActivity activity =
                            (AppCompatActivity) context;

                    if (activity
                            .getSupportFragmentManager()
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

    // =====================================
    // TEXT HELPER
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
    // RECYCLERVIEW SETTINGS
    // =====================================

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
                @NonNull View itemView) {

            super(itemView);
        }
    }
}
