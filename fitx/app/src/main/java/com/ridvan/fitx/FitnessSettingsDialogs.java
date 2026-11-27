package com.ridvan.fitx;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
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

    private static final String[] EXPERIENCE_LABELS = {
            "Select experience",
            "Beginner",
            "Intermediate"
    };

    private static final String[] EXPERIENCE_VALUES = {
            FitnessPreferences.NOT_SET,
            FitnessPreferences.BEGINNER,
            FitnessPreferences.INTERMEDIATE
    };

    private static final String[] ABILITY_LABELS = {
            "Yes", "No", "Not sure"
    };

    private static final String[] ABILITY_VALUES = {
            FitnessPreferences.YES,
            FitnessPreferences.NO,
            FitnessPreferences.UNSURE
    };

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

    // FITNESS REASSESSMENT

    public static void showFitnessDialog(
            Context context,
            Runnable onSaved) {

        LinearLayout content = createContainer(context);

        content.addView(createText(
                context,
                "Update your current exercise experience.",
                14,
                R.color.fitx_text_secondary
        ));

        Assessment squat = createAssessment(
                context,
                content,
                FitnessPreferences.SQUAT,
                "Squats",
                "Can you perform at least one squat with proper form?"
        );

        Assessment pushup = createAssessment(
                context,
                content,
                FitnessPreferences.PUSHUP,
                "Push-ups",
                "Can you perform at least one clean push-up?"
        );

        Assessment plank = createAssessment(
                context,
                content,
                FitnessPreferences.PLANK,
                "Plank",
                "Can you hold a plank for at least five seconds?"
        );

        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(content);

        AlertDialog dialog = createDialog(
                context,
                "Reassess Fitness Ability",
                scrollView
        );

        dialog.show();
        styleDialogButtons(context, dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {

                    if (!validate(context, squat)
                            || !validate(context, pushup)
                            || !validate(context, plank)) {

                        return;
                    }

                    boolean saved =
                            FitnessPreferences.saveExerciseAssessments(
                                    context,
                                    squat.getExperience(),
                                    pushup.getExperience(),
                                    plank.getExperience(),
                                    squat.getAbility(),
                                    pushup.getAbility(),
                                    plank.getAbility()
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

    // CREATE INDIVIDUAL EXERCISE QUESTION

    private static Assessment createAssessment(
            Context context,
            LinearLayout parent,
            String exercise,
            String name,
            String question) {

        Assessment assessment = new Assessment();
        assessment.name = name;

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);

        card.setBackgroundResource(
                R.drawable.bg_fitx_settings_card
        );

        int padding = dp(context, 16);

        card.setPadding(padding, padding, padding, padding);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        cardParams.topMargin = dp(context, 14);

        parent.addView(card, cardParams);

        TextView title = createText(
                context,
                name,
                17,
                R.color.fitx_text_primary
        );

        title.setTypeface(null, Typeface.BOLD);

        card.addView(title);

        Spinner spinner = new Spinner(
                context,
                Spinner.MODE_DROPDOWN
        );

        configureSpinner(
                context,
                spinner,
                EXPERIENCE_LABELS
        );

        spinner.setContentDescription(name + " experience");

        card.addView(
                spinner,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(context, 54)
                )
        );

        assessment.spinner = spinner;

        LinearLayout abilityPanel = new LinearLayout(context);

        abilityPanel.setOrientation(LinearLayout.VERTICAL);
        abilityPanel.setVisibility(View.GONE);

        card.addView(abilityPanel);

        TextView questionText = createText(
                context,
                question,
                14,
                R.color.fitx_text_primary
        );

        abilityPanel.addView(questionText);

        RadioGroup radioGroup = new RadioGroup(context);

        radioGroup.setOrientation(RadioGroup.VERTICAL);

        abilityPanel.addView(radioGroup);

        assessment.radioGroup = radioGroup;
        assessment.radioIds = new int[ABILITY_LABELS.length];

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

        for (int i = 0; i < ABILITY_LABELS.length; i++) {

            RadioButton button = new RadioButton(context);

            button.setId(View.generateViewId());
            button.setText(ABILITY_LABELS[i]);
            button.setTextSize(14);

            button.setTextColor(
                    color(context, R.color.fitx_text_primary)
            );

            button.setMinHeight(dp(context, 44));
            button.setButtonTintList(radioTint);

            radioGroup.addView(
                    button,
                    new RadioGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    )
            );

            assessment.radioIds[i] = button.getId();
        }

        spinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        abilityPanel.setVisibility(
                                FitnessPreferences.BEGINNER.equals(
                                        assessment.getExperience()
                                )
                                        ? View.VISIBLE
                                        : View.GONE
                        );
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {

                        abilityPanel.setVisibility(View.GONE);
                    }
                }
        );

        // Restore saved experience.

        String savedExperience =
                FitnessPreferences.getExperience(
                        context,
                        exercise
                );

        int selectedPosition = 0;

        for (int i = 0; i < EXPERIENCE_VALUES.length; i++) {

            if (EXPERIENCE_VALUES[i].equals(savedExperience)) {
                selectedPosition = i;
                break;
            }
        }

        spinner.setSelection(selectedPosition);

        // Restore saved beginner answer.

        String savedAbility =
                FitnessPreferences.getAbility(
                        context,
                        exercise
                );

        for (int i = 0; i < ABILITY_VALUES.length; i++) {

            if (ABILITY_VALUES[i].equals(savedAbility)) {
                radioGroup.check(assessment.radioIds[i]);
                break;
            }
        }

        abilityPanel.setVisibility(
                FitnessPreferences.BEGINNER.equals(savedExperience)
                        ? View.VISIBLE
                        : View.GONE
        );

        return assessment;
    }

    // VALIDATION

    private static boolean validate(
            Context context,
            Assessment assessment) {

        if (FitnessPreferences.NOT_SET.equals(
                assessment.getExperience())) {

            Toast.makeText(
                    context,
                    "Select your experience for " + assessment.name,
                    Toast.LENGTH_SHORT
            ).show();

            return false;
        }

        if (FitnessPreferences.BEGINNER.equals(
                assessment.getExperience())

                && FitnessPreferences.NOT_SET.equals(
                assessment.getAbility())) {

            Toast.makeText(
                    context,
                    "Answer the question for " + assessment.name,
                    Toast.LENGTH_SHORT
            ).show();

            return false;
        }

        return true;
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

    // ASSESSMENT MODEL

    private static class Assessment {

        String name;
        Spinner spinner;
        RadioGroup radioGroup;
        int[] radioIds;

        String getExperience() {

            int position = spinner.getSelectedItemPosition();

            if (position < 0
                    || position >= EXPERIENCE_VALUES.length) {

                return FitnessPreferences.NOT_SET;
            }

            return EXPERIENCE_VALUES[position];
        }

        String getAbility() {

            if (!FitnessPreferences.BEGINNER.equals(
                    getExperience())) {

                return FitnessPreferences.NOT_ASKED;
            }

            int checkedId =
                    radioGroup.getCheckedRadioButtonId();

            for (int i = 0; i < radioIds.length; i++) {

                if (radioIds[i] == checkedId) {
                    return ABILITY_VALUES[i];
                }
            }

            return FitnessPreferences.NOT_SET;
        }
    }
}