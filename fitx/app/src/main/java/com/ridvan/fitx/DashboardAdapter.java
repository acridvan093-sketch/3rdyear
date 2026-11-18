
package com.ridvan.fitx;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

public class DashboardAdapter
        extends RecyclerView.Adapter<
        DashboardAdapter.DashboardViewHolder> {

    private final Context context;

    // Spacing around each swipeable card.
    private static final int HORIZONTAL_MARGIN_DP = 10;
    private static final int VERTICAL_MARGIN_DP = 6;

    public DashboardAdapter(Context context) {
        this.context = context;
    }

    // Convert dp to pixels.
    private int dpToPx(int dp) {

        float density = context.getResources()
                .getDisplayMetrics().density;

        return Math.round(dp * density);
    }

    @NonNull
    @Override
    public DashboardViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        // =====================================
        // FULL SIZE VIEWPAGER PAGE
        // FIXES THE STARTUP CRASH
        // =====================================

        FrameLayout page =
                new FrameLayout(parent.getContext());

        page.setLayoutParams(
                new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                )
        );

        // =====================================
        // SELECT CARD LAYOUT
        // =====================================

        int layoutId;

        if (viewType == 0) {

            layoutId = R.layout.card_daily_quest;

        } else {

            layoutId = R.layout.card_activity_stats;
        }

        View card = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        layoutId,
                        page,
                        false
                );

        // =====================================
        // REDUCE VISIBLE CARD SIZE
        // =====================================

        FrameLayout.LayoutParams cardParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );

        int horizontalMargin =
                dpToPx(HORIZONTAL_MARGIN_DP);

        int verticalMargin =
                dpToPx(VERTICAL_MARGIN_DP);

        cardParams.setMargins(
                horizontalMargin,
                verticalMargin,
                horizontalMargin,
                verticalMargin
        );

        card.setLayoutParams(cardParams);

        // The visible card is smaller,
        // but its parent page is full size.
        page.addView(card);

        return new DashboardViewHolder(page, card);
    }

    @Override
    public void onBindViewHolder(
            @NonNull DashboardViewHolder holder,
            int position) {

        if (position == 0) {

            bindDailyQuest(holder.cardView);
        }
    }

    // =====================================
    // DAILY QUEST CARD
    // =====================================

    private void bindDailyQuest(View cardView) {

        boolean completed =
                DailyQuestProgress.isCompletedToday(
                        cardView.getContext()
                );

        updateIndicator(
                cardView.findViewById(R.id.squatStatus),
                completed
        );

        updateIndicator(
                cardView.findViewById(R.id.pushupStatus),
                completed
        );

        updateIndicator(
                cardView.findViewById(R.id.plankStatus),
                completed
        );

        // Start Workout button.
        View startButton =
                cardView.findViewById(R.id.startbutton);

        if (startButton != null) {

            startButton.setOnClickListener(view -> {

                Intent intent = new Intent(
                        context,
                        cameraActivity.class
                );

                context.startActivity(intent);
            });
        }
    }

    // =====================================
    // DAILY QUEST CHECKMARKS
    // =====================================

    private void updateIndicator(
            View indicator,
            boolean completed) {

        if (indicator == null) {
            return;
        }

        // Support checkbox-based indicators.
        if (indicator instanceof CheckBox) {

            CheckBox checkBox =
                    (CheckBox) indicator;

            checkBox.setChecked(completed);
            checkBox.setClickable(false);

        } else if (indicator instanceof TextView) {

            // Support TextView circle indicators.
            TextView textView =
                    (TextView) indicator;

            textView.setText(
                    completed ? "✓" : ""
            );

            textView.setTextColor(
                    Color.parseColor("#FF7900")
            );

            textView.setGravity(Gravity.CENTER);

        } else if (indicator instanceof ImageView) {

            // Support ImageView indicators.
            ImageView imageView =
                    (ImageView) indicator;

            if (completed) {

                imageView.setImageResource(
                        android.R.drawable
                                .checkbox_on_background
                );

                imageView.setColorFilter(
                        Color.parseColor("#FF7900")
                );

            } else {

                imageView.setImageDrawable(null);
                imageView.clearColorFilter();
            }
        }
    }

    // =====================================
    // VIEWPAGER SETTINGS
    // =====================================

    @Override
    public int getItemViewType(int position) {
        return position;
    }

    @Override
    public int getItemCount() {
        return 2;
    }

    // =====================================
    // VIEW HOLDER
    // =====================================

    static class DashboardViewHolder
            extends RecyclerView.ViewHolder {

        final View cardView;

        DashboardViewHolder(
                @NonNull View page,
                View cardView) {

            super(page);

            this.cardView = cardView;
        }
    }
}
