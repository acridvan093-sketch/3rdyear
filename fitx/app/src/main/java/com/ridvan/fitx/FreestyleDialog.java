
package com.ridvan.fitx;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

public class FreestyleDialog extends DialogFragment {

    private int dp(int value) {

        float density =
                getResources()
                        .getDisplayMetrics().density;

        return Math.round(value * density);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {

        Dialog dialog =
                new Dialog(requireContext());

        dialog.requestWindowFeature(
                Window.FEATURE_NO_TITLE
        );

        dialog.setContentView(
                R.layout.dialog_freestyle
        );

        dialog.setCanceledOnTouchOutside(false);

        // =====================================
        // DIM HOME BACKGROUND
        // =====================================

        Window window = dialog.getWindow();

        if (window != null) {

            window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT)
            );

            window.addFlags(
                    WindowManager.LayoutParams
                            .FLAG_DIM_BEHIND
            );

            WindowManager.LayoutParams attributes =
                    window.getAttributes();

            attributes.dimAmount = 0.75f;

            window.setAttributes(attributes);
        }

        // =====================================
        // CLOSE BUTTON
        // =====================================

        View closeButton =
                dialog.findViewById(
                        R.id.closeFreestyleDialog
                );

        closeButton.setOnClickListener(
                view -> dismiss()
        );

        // =====================================
        // RESPONSIVE EXERCISE LIST
        // =====================================

        RecyclerView recycler =
                dialog.findViewById(
                        R.id.freestyleExerciseRecycler
                );

        int screenWidth =
                getResources()
                        .getDisplayMetrics()
                        .widthPixels;

        int dialogWidth =
                Math.min(
                        screenWidth - dp(24),
                        dp(960)
                );

        int contentWidth =
                dialogWidth - dp(32);

        boolean showThree =
                contentWidth >= dp(690);

        int cardSpace =
                showThree
                        ? contentWidth / 3
                        : contentWidth;

        int cardWidth =
                cardSpace - dp(12);

        LinearLayoutManager layoutManager =
                new LinearLayoutManager(
                        requireContext(),
                        LinearLayoutManager.HORIZONTAL,
                        false
                );

        recycler.setLayoutManager(layoutManager);

        // =====================================
        // CONNECT EXERCISE START BUTTONS
        // =====================================

        FreestyleExerciseAdapter adapter =
                new FreestyleExerciseAdapter(
                        cardWidth,
                        exerciseId -> {

                            if (!isAdded()) {
                                return;
                            }

                            Intent intent =
                                    FreestyleCameraActivity
                                            .createIntent(
                                                    requireContext(),
                                                    exerciseId
                                            );

                            dismiss();

                            startActivity(intent);
                        }
                );

        recycler.setAdapter(adapter);

        if (!showThree) {

            PagerSnapHelper snapHelper =
                    new PagerSnapHelper();

            snapHelper.attachToRecyclerView(
                    recycler
            );
        }

        View swipeHint =
                dialog.findViewById(
                        R.id.freestyleSwipeHint
                );

        swipeHint.setVisibility(
                showThree
                        ? View.GONE
                        : View.VISIBLE
        );

        return dialog;
    }

    // =====================================
    // DIALOG WIDTH
    // =====================================

    @Override
    public void onStart() {

        super.onStart();

        Dialog dialog = getDialog();

        if (dialog == null) {
            return;
        }

        Window window = dialog.getWindow();

        if (window == null) {
            return;
        }

        int screenWidth =
                getResources()
                        .getDisplayMetrics()
                        .widthPixels;

        int dialogWidth =
                Math.min(
                        screenWidth - dp(24),
                        dp(960)
                );

        window.setLayout(
                dialogWidth,
                WindowManager.LayoutParams.WRAP_CONTENT
        );
    }
}
