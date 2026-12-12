package com.ridvan.fitx;

import android.content.Context;
import android.content.res.ColorStateList;

import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;

import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

public final class FitnessSettingsDialogs {



    private FitnessSettingsDialogs() {
    }

    // EDIT HEIGHT

    public static void showHeightDialog(
            Context context,
            Runnable onSaved) {

        LinearLayout content = createContainer(context);

        TextView description = createText(
                context,
                "Enter your height in centimeters, or leave it blank.",
                14,
                R.color.fitx_text_secondary
        );

        content.addView(description);

        EditText input = new EditText(context);

        input.setSingleLine(true);

        input.setInputType(
                InputType.TYPE_CLASS_NUMBER
                        | InputType.TYPE_NUMBER_FLAG_DECIMAL
        );

        input.setHint("Height in cm");

        input.setTextColor(
                color(context, R.color.fitx_text_primary)
        );

        input.setHintTextColor(
                color(context, R.color.fitx_text_muted)
        );

        input.setBackgroundResource(
                R.drawable.bg_fitx_settings_icon
        );

        input.setPadding(dp(context, 16), 0,
                dp(context, 16), 0);

        float savedHeight =
                FitnessPreferences.getHeightCm(context);

        if (savedHeight > 0) {
            input.setText(
                    formatHeight(savedHeight)
            );
        }

        LinearLayout.LayoutParams inputParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(context, 54)
                );

        inputParams.topMargin = dp(context, 16);

        content.addView(input, inputParams);

        AlertDialog dialog = createDialog(
                context,
                "Edit Height",
                content
        );

        dialog.show();
        styleDialogButtons(context, dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {

                    String value = input.getText()
                            .toString().trim();

                    float height = 0f;

                    try {
                        if (!value.isEmpty()) {
                            height = Float.parseFloat(
                                    value.replace(',', '.')
                            );
                        }
                    } catch (NumberFormatException exception) {
                        input.setError("Enter a valid height");
                        return;
                    }

                    if (!value.isEmpty() &&
                            (Float.isNaN(height)
                                    || Float.isInfinite(height)
                                    || height < 50f
                                    || height > 250f)) {

                        input.setError(
                                "Enter 50–250 cm or leave blank"
                        );

                        return;
                    }

                    if (!FitnessPreferences.setHeightCm(
                            context, height)) {

                        showSaveError(context);
                        return;
                    }

                    dialog.dismiss();

                    if (onSaved != null) {
                        onSaved.run();
                    }
                });
    }

    // EDIT WEIGHT RANGE

    public static void showWeightDialog(
            Context context,
            Runnable onSaved) {

        LinearLayout content = createContainer(context);

        content.addView(createText(
                context,
                "Select your current weight range.",
                14,
                R.color.fitx_text_secondary
        ));

        Spinner spinner = new Spinner(
                context,
                Spinner.MODE_DROPDOWN
        );

        configureSpinner(
                context,
                spinner,
                FitnessPreferences.getWeightOptions()
        );

        spinner.setSelection(
                FitnessPreferences.getWeightPosition(
                        FitnessPreferences.getWeightRangeId(
                                context
                        )
                )
        );

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(context, 56)
                );

        params.topMargin = dp(context, 16);

        content.addView(spinner, params);

        AlertDialog dialog = createDialog(
                context,
                "Edit Weight Range",
                content
        );

        dialog.show();
        styleDialogButtons(context, dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {

                    int position =
                            spinner.getSelectedItemPosition();

                    if (position <= 0) {

                        Toast.makeText(
                                context,
                                "Select a weight range or Prefer not to say",
                                Toast.LENGTH_SHORT
                        ).show();

                        return;
                    }

                    boolean saved =
                            FitnessPreferences.setWeightRange(
                                    context,
                                    FitnessPreferences.getWeightId(
                                            position
                                    )
                            );

                    if (!saved) {
                        showSaveError(context);
                        return;
                    }

                    dialog.dismiss();

                    if (onSaved != null) {
                        onSaved.run();
                    }
                });
    }
// =====================================
// OVERALL FITNESS REASSESSMENT
// =====================================

    public static void showFitnessDialog(
            Context context,
            Runnable onSaved) {

        LinearLayout content = createContainer(context);

        content.addView(createText(
                context,
                "How comfortable are you with squats, "
                        + "push-ups and plank?",
                16,
                R.color.fitx_text_primary
        ));

        RadioGroup radioGroup = new RadioGroup(context);

        radioGroup.setOrientation(RadioGroup.VERTICAL);

        content.addView(radioGroup);

        String[] descriptions = {
                "Beginner\nI find these exercises difficult.",

                "Intermediate\nI can perform these exercises "
                        + "with basic confidence.",

                "Pro\nI can perform these exercises "
                        + "comfortably with proper form."
        };

        String[] levels = {
                FitnessPreferences.BEGINNER,
                FitnessPreferences.INTERMEDIATE,
                FitnessPreferences.PRO
        };

        int[] radioIds = new int[levels.length];

        ColorStateList radioTint = new ColorStateList(
                new int[][]{
                        {android.R.attr.state_checked},
                        {-android.R.attr.state_checked}
                },
                new int[]{
                        color(context, R.color.fitx_green),
                        color(context, R.color.fitx_text_muted)
                }
        );

        String savedLevel = getOverallFitnessLevel(context);

        for (int i = 0; i < levels.length; i++) {

            RadioButton button = new RadioButton(context);

            button.setId(View.generateViewId());

            button.setText(descriptions[i]);

            button.setTextSize(15);

            button.setTextColor(
                    color(context, R.color.fitx_text_primary)
            );

            button.setButtonTintList(radioTint);

            button.setMinHeight(dp(context, 76));

            button.setPadding(
                    dp(context, 8),
                    dp(context, 10),
                    dp(context, 8),
                    dp(context, 10)
            );

            radioIds[i] = button.getId();

            radioGroup.addView(
                    button,
                    new RadioGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    )
            );

            if (levels[i].equals(savedLevel)) {

                radioGroup.check(radioIds[i]);
            }
        }

        content.addView(createText(
                context,
                "Changes will not reset your XP or current level.",
                13,
                R.color.fitx_text_secondary
        ));

        ScrollView scrollView = new ScrollView(context);

        scrollView.addView(content);

        AlertDialog dialog = createDialog(
                context,
                "Reassess Fitness Level",
                scrollView
        );

        dialog.show();

        styleDialogButtons(context, dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {

                    int checkedId =
                            radioGroup.getCheckedRadioButtonId();

                    int selectedIndex = -1;

                    for (int i = 0; i < radioIds.length; i++) {

                        if (radioIds[i] == checkedId) {

                            selectedIndex = i;

                            break;
                        }
                    }

                    if (selectedIndex == -1) {

                        Toast.makeText(
                                context,
                                "Select your fitness level",
                                Toast.LENGTH_SHORT
                        ).show();

                        return;
                    }

                    String experience;
                    String ability;

                    if (selectedIndex == 0) {

                        // Beginner.

                        experience = FitnessPreferences.BEGINNER;

                        ability = FitnessPreferences.NO;

                    } else if (selectedIndex == 1) {

                        // Intermediate.

                        experience = FitnessPreferences.BEGINNER;

                        ability = FitnessPreferences.YES;

                    } else {

                        // Pro.

                        experience = FitnessPreferences.INTERMEDIATE;

                        ability = FitnessPreferences.NOT_ASKED;
                    }

                    boolean saved =
                            FitnessPreferences.saveExerciseAssessments(
                                    context,

                                    experience,
                                    experience,
                                    experience,

                                    ability,
                                    ability,
                                    ability
                            );

                    if (!saved) {

                        showSaveError(context);

                        return;
                    }

                    dialog.dismiss();

                    if (onSaved != null) {

                        onSaved.run();
                    }
                });
    }

// =====================================
// RETRIEVE OVERALL FITNESS LEVEL
// =====================================

    public static String getOverallFitnessLevel(
            Context context) {

        String[] exercises = {
                FitnessPreferences.SQUAT,
                FitnessPreferences.PUSHUP,
                FitnessPreferences.PLANK
        };

        int beginnerCount = 0;

        int intermediateCount = 0;

        int proCount = 0;

        for (String exercise : exercises) {

            String experience =
                    FitnessPreferences.getExperience(
                            context,
                            exercise
                    );

            String ability =
                    FitnessPreferences.getAbility(
                            context,
                            exercise
                    );

            if (FitnessPreferences.INTERMEDIATE.equals(
                    experience)) {

                proCount++;

            } else if (FitnessPreferences.BEGINNER.equals(
                    experience)) {

                if (FitnessPreferences.YES.equals(ability)) {

                    intermediateCount++;

                } else {

                    beginnerCount++;
                }
            }
        }

        int totalAssessments =
                beginnerCount
                        + intermediateCount
                        + proCount;

        if (totalAssessments != exercises.length) {

            return FitnessPreferences.NOT_SET;
        }

        if (beginnerCount > 0) {

            return FitnessPreferences.BEGINNER;
        }

        if (intermediateCount > 0) {

            return FitnessPreferences.INTERMEDIATE;
        }

        return FitnessPreferences.PRO;
    }

// =====================================
// OVERALL FITNESS LABEL
// =====================================

    public static String getOverallFitnessLabel(
            Context context) {

        String level = getOverallFitnessLevel(context);

        if (FitnessPreferences.BEGINNER.equals(level)) {

            return "Beginner";
        }

        if (FitnessPreferences.INTERMEDIATE.equals(level)) {

            return "Intermediate";
        }

        if (FitnessPreferences.PRO.equals(level)) {

            return "Pro";
        }

        return "Not set";
    }

    // DROPDOWN STYLING

    private static void configureSpinner(
            Context context,
            Spinner spinner,
            String[] options) {

        ArrayAdapter<String> adapter =
                new ArrayAdapter<String>(
                        context,
                        android.R.layout.simple_spinner_item,
                        options
                ) {

                    @Override
                    public View getView(
                            int position,
                            View convertView,
                            ViewGroup parent) {

                        TextView text = (TextView) super.getView(
                                position, convertView, parent
                        );

                        text.setTextSize(15);

                        text.setTextColor(
                                color(context,
                                        position == 0
                                                ? R.color.fitx_text_muted
                                                : R.color.fitx_green)
                        );

                        return text;
                    }

                    @Override
                    public View getDropDownView(
                            int position,
                            View convertView,
                            ViewGroup parent) {

                        TextView text =
                                (TextView) super.getDropDownView(
                                        position, convertView, parent
                                );

                        text.setMinHeight(dp(context, 48));
                        text.setTextSize(15);

                        text.setTextColor(
                                color(context,
                                        R.color.fitx_text_primary)
                        );

                        text.setBackgroundColor(
                                color(context, R.color.fitx_card)
                        );

                        return text;
                    }
                };

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinner.setAdapter(adapter);

        spinner.setPopupBackgroundDrawable(
                new ColorDrawable(
                        color(context, R.color.fitx_card)
                )
        );

        spinner.setBackgroundTintList(
                ColorStateList.valueOf(
                        color(context, R.color.fitx_green)
                )
        );
    }

    // DIALOG UTILITIES

    private static AlertDialog createDialog(
            Context context,
            String title,
            View content) {

        return new AlertDialog.Builder(
                context,
                R.style.FitXPhotoDialogTheme
        )
                .setTitle(title)
                .setView(content)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
    }

    private static void styleDialogButtons(
            Context context,
            AlertDialog dialog) {

        int green = color(context, R.color.fitx_green);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(green);

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setTextColor(green);
    }

    private static LinearLayout createContainer(Context context) {

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        layout.setPadding(
                dp(context, 20),
                dp(context, 16),
                dp(context, 20),
                dp(context, 20)
        );

        return layout;
    }

    private static TextView createText(
            Context context,
            String value,
            float size,
            int colorId) {

        TextView text = new TextView(context);

        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color(context, colorId));

        return text;
    }

    public static String formatHeight(float height) {

        if (height == (int) height) {
            return String.valueOf((int) height);
        }

        return Float.toString(height);
    }

    private static void showSaveError(Context context) {

        Toast.makeText(
                context,
                "Unable to save your information",
                Toast.LENGTH_SHORT
        ).show();
    }

    private static int color(Context context, int id) {
        return ContextCompat.getColor(context, id);
    }

    private static int dp(Context context, float value) {

        return Math.round(
                value * context.getResources()
                        .getDisplayMetrics().density
        );
    }


}