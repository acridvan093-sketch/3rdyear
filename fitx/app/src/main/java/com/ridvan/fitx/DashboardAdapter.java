package com.ridvan.fitx;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

public  class DashboardAdapter
        extends RecyclerView.Adapter<DashboardAdapter.DashboardViewHolder> {

    private final View.OnClickListener workoutClickListener;

    public DashboardAdapter(View.OnClickListener workoutClickListener) {
        this.workoutClickListener = workoutClickListener;
    }

    @NonNull
    @Override
    public DashboardViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {

        int layoutId;

        if (viewType == 0) {
            layoutId = R.layout.card_daily_quest;
        } else {
            layoutId = R.layout.card_activity_stats;
        }

        View view = LayoutInflater.from(parent.getContext())
                .inflate(layoutId, parent, false);

        // ViewPager2 requires each page to fill its viewport.
        view.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        return new DashboardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull DashboardViewHolder holder, int position) {

        if (position == 0) {
            View startButton = holder.itemView.findViewById(R.id.startbutton);

            if (startButton != null) {
                startButton.setOnClickListener(workoutClickListener);
            }
        }
    }

    @Override
    public int getItemCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return position;
    }

    public static class DashboardViewHolder extends RecyclerView.ViewHolder {

        DashboardViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}
