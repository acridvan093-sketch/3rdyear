package com.ridvan.fitx;

import android.content.Context;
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

    private final String[] exerciseIds;

    // =====================================
    // CONSTRUCTOR
    // =====================================

    public FreestyleExerciseAdapter(
            int itemWidthPx,
            String assignedPushupId,
            StartListener listener) {

        this.itemWidthPx = itemWidthPx;

        this.listener = listener;

        // Select the push-up variation assigned
        // to the current Daily Quest.

        String pushupId =
                FreestyleRecords.KNEE_PUSHUPS
                        .equals(assignedPushupId)

                        ? FreestyleRecords.KNEE_PUSHUPS

                        : FreestyleRecords.PUSHUPS;

        // Keep the original exercise order.

        exerciseIds = new String[]{

                pushupId,

                FreestyleRecords.SQUATS,

                FreestyleRecords.PLANK
        };
    }

    // =====================================
    // CREATE EXERCISE CARD
    // =====================================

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

        params.setMargins(
                margin,
                0,
                margin,
                0
        );

        view.setLayoutParams(params);

        return new ExerciseViewHolder(view);
    }

    // =====================================
    // BIND EXERCISE CARD
    // =====================================

    @Override
    public void onBindViewHolder(
            @NonNull ExerciseViewHolder holder,
            int position) {

        Context context =
                holder.itemView.getContext();

        String id =
                exerciseIds[position];

        // Dynamically retrieve the exercise name.

        String name =
                FreestyleRecords.getExerciseName(id);

        holder.exerciseName.setText(name);

        // Retrieve the correct personal best.
        // Knee and standard push-ups have
        // separate stored records.

        int personalBest =
                FreestyleRecords.getBest(
                        context,
                        id
                );

        holder.bestValue.setText(
                String.valueOf(personalBest)
        );

        // =====================================
        // PLANK
        // =====================================

        if (FreestyleRecords.PLANK.equals(id)) {

            holder.bestUnit.setText("sec");

            holder.exerciseImage.setImageResource(
                    R.drawable.fitx_illustration_plank
            );

            holder.exerciseImage.setContentDescription(
                    "Plank illustration"
            );

            // =====================================
            // SQUATS
            // =====================================

        } else if (
                FreestyleRecords.SQUATS.equals(id)) {

            holder.bestUnit.setText("reps");

            holder.exerciseImage.setImageResource(
                    R.drawable.fitx_illustration_squats
            );

            holder.exerciseImage.setContentDescription(
                    "Squats illustration"
            );

            // =====================================
            // KNEE PUSH-UPS
            // =====================================

        } else if (
                FreestyleRecords.KNEE_PUSHUPS.equals(id)) {

            holder.bestUnit.setText("reps");

            // Use a dedicated knee push-up
            // illustration if one is available.

            int kneeIllustrationId =
                    context.getResources().getIdentifier(

                            "fitx_illustration_knee_pushups",

                            "drawable",

                            context.getPackageName()
                    );

            if (kneeIllustrationId != 0) {

                holder.exerciseImage.setImageResource(
                        kneeIllustrationId
                );

                holder.exerciseImage.setContentDescription(
                        "Knee push-ups illustration"
                );

            } else {

                // Temporary fallback to the existing
                // push-up illustration.

                holder.exerciseImage.setImageResource(
                        R.drawable.fitx_illustration_pushups
                );

                holder.exerciseImage.setContentDescription(
                        "General push-up illustration"
                );
            }

            // =====================================
            // STANDARD PUSH-UPS
            // =====================================

        } else {

            holder.bestUnit.setText("reps");

            holder.exerciseImage.setImageResource(
                    R.drawable.fitx_illustration_pushups
            );

            holder.exerciseImage.setContentDescription(
                    "Standard push-ups illustration"
            );
        }

        // =====================================
        // DYNAMIC START BUTTON
        // =====================================

        holder.startButton.setText(
                "Start " + name
        );

        holder.startButton.setOnClickListener(view -> {

            if (listener != null) {

                listener.onStartExercise(id);
            }
        });
    }

    // =====================================
    // EXERCISE COUNT
    // =====================================

    @Override
    public int getItemCount() {

        return exerciseIds.length;
    }

    // =====================================
    // VIEW HOLDER
    // =====================================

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