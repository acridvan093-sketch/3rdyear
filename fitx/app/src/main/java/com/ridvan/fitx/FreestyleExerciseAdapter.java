package com.ridvan.fitx;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

public class FreestyleExerciseAdapter
        extends RecyclerView.Adapter<
        FreestyleExerciseAdapter.ExerciseViewHolder> {

    public interface StartListener {
        void onStartExercise(String exerciseId);
    }

    private final StartListener listener;
    private final int itemWidthPx;

    private final String[] exerciseNames = {
            "Push-ups",
            "Squats",
            "Plank"
    };

    private final String[] exerciseIds = {
            FreestyleRecords.PUSHUPS,
            FreestyleRecords.SQUATS,
            FreestyleRecords.PLANK
    };

    public FreestyleExerciseAdapter(
            int itemWidthPx,
            StartListener listener) {

        this.itemWidthPx = itemWidthPx;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ExerciseViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        R.layout.item_freestyle_exercise,
                        parent,
                        false
                );

        int margin = Math.round(
                6 * parent.getResources()
                        .getDisplayMetrics().density
        );

        RecyclerView.LayoutParams params =
                new RecyclerView.LayoutParams(
                        itemWidthPx,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );

        params.setMargins(margin, 0, margin, 0);

        view.setLayoutParams(params);

        return new ExerciseViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ExerciseViewHolder holder,
            int position) {

        String name = exerciseNames[position];
        String id = exerciseIds[position];

        holder.exerciseName.setText(name);

        int personalBest =
                FreestyleRecords.getBest(
                        holder.itemView.getContext(),
                        id
                );

        holder.bestValue.setText(
                String.valueOf(personalBest)
        );

        if (FreestyleRecords.PLANK.equals(id)) {

            holder.bestUnit.setText("sec");

            holder.exerciseImage.setImageResource(
                    R.drawable.fitx_illustration_plank
            );

        } else if (FreestyleRecords.SQUATS.equals(id)) {

            holder.bestUnit.setText("reps");

            holder.exerciseImage.setImageResource(
                    R.drawable.fitx_illustration_squats
            );

        } else {

            holder.bestUnit.setText("reps");

            holder.exerciseImage.setImageResource(
                    R.drawable.fitx_illustration_pushups
            );
        }

        holder.exerciseImage.setContentDescription(
                name + " illustration"
        );

        holder.startButton.setText(
                "Start " + name
        );

        holder.startButton.setOnClickListener(
                view -> listener.onStartExercise(id)
        );
    }

    @Override
    public int getItemCount() {
        return exerciseNames.length;
    }

    static class ExerciseViewHolder
            extends RecyclerView.ViewHolder {

        final ImageView exerciseImage;
        final TextView exerciseName;
        final TextView bestValue;
        final TextView bestUnit;
        final Button startButton;

        ExerciseViewHolder(@NonNull View itemView) {

            super(itemView);

            exerciseImage =
                    itemView.findViewById(
                            R.id.exerciseImage
                    );

            exerciseName =
                    itemView.findViewById(
                            R.id.exerciseName
                    );

            bestValue =
                    itemView.findViewById(
                            R.id.exerciseBestValue
                    );

            bestUnit =
                    itemView.findViewById(
                            R.id.exerciseBestUnit
                    );

            startButton =
                    itemView.findViewById(
                            R.id.startExerciseButton
                    );
        }
    }
}
