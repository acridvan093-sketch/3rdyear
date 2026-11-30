
package com.ridvan.fitx;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.Manifest;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Button;
import android.widget.CheckBox;

import androidx.core.app.ActivityCompat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class OnboardingActivity
        extends AppCompatActivity {

    // =====================================
    // ONBOARDING STEPS
    // =====================================

    private static final int STEP_PROFILE = 0;
    private static final int STEP_BODY = 1;
    private static final int STEP_FITNESS = 2;
    private static final int STEP_SCHEDULE = 3;

    private static final int NOTIFICATION_REQUEST = 302;

    private int currentStep = STEP_PROFILE;

    private View profileStep;
    private View bodyStep;
    private View fitnessStep;

    private ScrollView scrollView;

    private TextView stepText;
    private TextView nextButton;
    private TextView backButton;

    private ProgressBar progressBar;

    private EditText usernameInput;
    private EditText heightInput;

    private Spinner weightSpinner;

    private LinearLayout exerciseContainer;

    private ExerciseAssessment squatAssessment;
    private ExerciseAssessment pushupAssessment;
    private ExerciseAssessment plankAssessment;

    private boolean saving = false;
    // =====================================
// WORKOUT SCHEDULE SURVEY
// =====================================

    private View scheduleStep;

    private Button startTimeButton;
    private Button endTimeButton;

    private TextView windowSummary;
    private TextView windowError;

    private CheckBox remindersCheckBox;

    private TimePickerDialog activeTimePicker;

// -1 means the user has not selected a time.

    private int selectedStart = -1;
    private int selectedEnd = -1;

    // =====================================
    // EXPERIENCE OPTIONS
    // =====================================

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

            "Yes",
            "No",
            "Not sure"
    };

    private static final String[] ABILITY_VALUES = {

            FitnessPreferences.YES,
            FitnessPreferences.NO,
            FitnessPreferences.UNSURE
    };


    // =====================================
    // INITIALIZATION
    // =====================================
    // =====================================
// INITIALIZE WORKOUT SCHEDULE
// =====================================

    private void setupWorkoutSchedule() {

        scheduleStep =
                findViewById(R.id.onboardingScheduleStep);

        startTimeButton =
                findViewById(R.id.onboardingStartTime);

        endTimeButton =
                findViewById(R.id.onboardingEndTime);

        windowSummary =
                findViewById(R.id.onboardingWindowSummary);

        windowError =
                findViewById(R.id.onboardingWindowError);

        remindersCheckBox =
                findViewById(R.id.onboardingReminders);

        // Preserve an already saved schedule if
        // onboarding was interrupted during saving.

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            selectedStart =
                    DailyGoalsPreferences.getStartTime(this);

            selectedEnd =
                    DailyGoalsPreferences.getEndTime(this);

            remindersCheckBox.setChecked(
                    DailyGoalsPreferences
                            .areRemindersEnabled(this)
            );
        }

        startTimeButton.setOnClickListener(
                view -> openScheduleTimePicker(true)
        );

        endTimeButton.setOnClickListener(
                view -> openScheduleTimePicker(false)
        );
    }

// =====================================
// WORKOUT TIME PICKER
// =====================================

    private void openScheduleTimePicker(boolean isStart) {

        if (saving) {
            return;
        }

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            showMessage("Your workout window is already saved.");

            return;
        }

        if (!isStart && selectedStart < 0) {

            showMessage("Select your start time first.");

            return;
        }

        int selected = isStart
                ? selectedStart
                : selectedEnd;

        // These are only the initial positions
        // of the time picker, not saved times.

        if (selected < 0) {

            if (isStart) {

                java.util.Calendar now =
                        java.util.Calendar.getInstance();

                selected =
                        now.get(java.util.Calendar.HOUR_OF_DAY)
                                * 60
                                + now.get(java.util.Calendar.MINUTE);

                selected = Math.min(selected, 1438);

            } else {

                selected = Math.min(
                        selectedStart + 60,
                        1439
                );
            }
        }

        if (activeTimePicker != null) {

            activeTimePicker.dismiss();
        }

        activeTimePicker = new TimePickerDialog(

                this,

                R.style.FitXTimePickerTheme,

                (picker, hour, minute) -> {

                    int time = hour * 60 + minute;

                    if (isStart) {

                        if (time >= 1439) {

                            showMessage(
                                    "Choose a start time before 11:59 PM."
                            );

                            return;
                        }

                        selectedStart = time;

                        // Remove an old end time if it
                        // no longer forms a valid window.

                        if (!DailyGoalsPreferences.isValidWindow(
                                selectedStart,
                                selectedEnd)) {

                            selectedEnd = -1;
                        }

                    } else {

                        selectedEnd = time;
                    }

                    updateScheduleDisplay();
                },

                selected / 60,

                selected % 60,

                false
        );

        activeTimePicker.setOnDismissListener(
                dialog -> activeTimePicker = null
        );

        activeTimePicker.show();
    }

// =====================================
// DISPLAY WORKOUT SCHEDULE
// =====================================

    private void updateScheduleDisplay() {

        if (startTimeButton == null
                || endTimeButton == null) {

            return;
        }

        startTimeButton.setText(

                selectedStart < 0

                        ? "Select start time"

                        : DailyGoalsPreferences.formatTime(
                        selectedStart
                )
        );

        endTimeButton.setText(

                selectedEnd < 0

                        ? "Select end time"

                        : DailyGoalsPreferences.formatTime(
                        selectedEnd
                )
        );

        boolean alreadySaved =
                DailyGoalsPreferences
                        .hasConfiguredWorkoutWindow(this);

        startTimeButton.setEnabled(
                !saving && !alreadySaved
        );

        endTimeButton.setEnabled(
                selectedStart >= 0
                        && !saving
                        && !alreadySaved
        );

        startTimeButton.setAlpha(
                startTimeButton.isEnabled() ? 1f : 0.5f
        );

        endTimeButton.setAlpha(
                endTimeButton.isEnabled() ? 1f : 0.5f
        );

        boolean valid =
                DailyGoalsPreferences.isValidWindow(
                        selectedStart,
                        selectedEnd
                );

        if (selectedStart < 0 || selectedEnd < 0) {

            windowSummary.setText(
                    "Select your preferred workout times"
            );

            windowError.setVisibility(View.GONE);

        } else if (!valid) {

            windowSummary.setText(
                    "Invalid workout window"
            );

            windowError.setText(
                    "End time must be later than start time "
                            + "and no more than 5 hours after it."
            );

            windowError.setVisibility(View.VISIBLE);

        } else {

            windowSummary.setText(
                    "Workout window: "
                            + DailyGoalsPreferences.formatDuration(
                            selectedEnd - selectedStart
                    )
            );

            windowError.setVisibility(View.GONE);
        }

        if (currentStep == STEP_SCHEDULE) {

            nextButton.setEnabled(valid && !saving);

            nextButton.setAlpha(
                    valid && !saving ? 1f : 0.5f
            );
        }
    }

// =====================================
// VALIDATE WORKOUT SCHEDULE
// =====================================

    private boolean validateWorkoutSchedule() {

        if (selectedStart < 0 || selectedEnd < 0) {

            showMessage(
                    "Please select both workout times."
            );

            return false;
        }

        if (!DailyGoalsPreferences.isValidWindow(
                selectedStart,
                selectedEnd)) {

            showMessage(
                    "Select a valid workout window of up to 5 hours."
            );

            return false;
        }

        return true;
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        // REQUIRE AUTHENTICATED AND VERIFIED ACCOUNT

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            Intent intent = new Intent(
                    this,
                    AuthActivity.class
            );

            intent.setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TASK
            );

            startActivity(intent);

            finish();

            return;
        }

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_onboarding);

        initializeViews();

        setupWeightSpinner();

        setupFitnessAssessment();

        setupWorkoutSchedule();

        setupNavigation();

        setupWindowInsets();

        if (savedInstanceState != null) {

            restoreState(savedInstanceState);

        } else {

            loadExistingUsername();
        }

        updateScheduleDisplay();

        showStep(currentStep);
    }

    // =====================================
    // INITIALIZE XML VIEWS
    // =====================================

    private void initializeViews() {

        profileStep =
                findViewById(
                        R.id.onboardingProfileStep
                );

        bodyStep =
                findViewById(
                        R.id.onboardingBodyStep
                );

        fitnessStep =
                findViewById(
                        R.id.onboardingFitnessStep
                );

        scrollView =
                findViewById(
                        R.id.onboardingScroll
                );

        stepText =
                findViewById(
                        R.id.onboardingStepText
                );

        nextButton =
                findViewById(
                        R.id.onboardingNext
                );

        backButton =
                findViewById(
                        R.id.onboardingBack
                );

        progressBar =
                findViewById(
                        R.id.onboardingProgress
                );

        usernameInput =
                findViewById(
                        R.id.onboardingUsername
                );

        heightInput =
                findViewById(
                        R.id.onboardingHeight
                );

        weightSpinner =
                findViewById(
                        R.id.onboardingWeight
                );

        exerciseContainer =
                findViewById(
                        R.id.onboardingExerciseContainer
                );
    }

    // =====================================
    // EXISTING USERNAME
    // =====================================

// =====================================
// LOAD ACCOUNT-SPECIFIC USERNAME
// =====================================

    private void loadExistingUsername() {

        SharedPreferences preferences =
                UserStorage.getPreferences(
                        this,
                        "fitx_profile"
                );

        String savedUsername =
                preferences.getString(
                        "username",
                        ""
                );

        if (savedUsername != null) {

            usernameInput.setText(
                    savedUsername
            );
        }
    }

    // =====================================
    // WEIGHT RANGE DROPDOWN
    // =====================================

    private void setupWeightSpinner() {

        configureSpinner(
                weightSpinner,
                FitnessPreferences.getWeightOptions()
        );
    }

    // =====================================
    // CREATE FITNESS QUESTIONS
    // =====================================

    private void setupFitnessAssessment() {

        exerciseContainer.removeAllViews();

        squatAssessment =
                createExerciseAssessment(
                        "Squats",
                        "Can you perform at least one squat with proper form?"
                );

        pushupAssessment =
                createExerciseAssessment(
                        "Push-ups",
                        "Can you perform at least one clean push-up?"
                );

        plankAssessment =
                createExerciseAssessment(
                        "Plank",
                        "Can you hold a plank for at least five seconds?"
                );
    }

    // =====================================
    // CREATE AN EXERCISE CARD
    // =====================================

    private ExerciseAssessment createExerciseAssessment(
            String exerciseName,
            String beginnerQuestion) {

        ExerciseAssessment assessment =
                new ExerciseAssessment();

        assessment.name = exerciseName;

        // Main exercise card.

        LinearLayout card =
                new LinearLayout(this);

        card.setOrientation(
                LinearLayout.VERTICAL
        );

        card.setPadding(
                dp(18),
                dp(18),
                dp(18),
                dp(18)
        );

        card.setBackgroundResource(
                R.drawable.bg_fitx_settings_card
        );

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        cardParams.topMargin = dp(14);

        exerciseContainer.addView(
                card,
                cardParams
        );

        // Exercise name.

        TextView title =
                new TextView(this);

        title.setText(exerciseName);

        title.setTextSize(19);

        title.setTypeface(
                null,
                Typeface.BOLD
        );

        title.setTextColor(
                color(R.color.fitx_text_primary)
        );

        card.addView(title);

        // Experience dropdown.

        Spinner spinner =
                new Spinner(
                        this,
                        Spinner.MODE_DROPDOWN
                );

        configureSpinner(
                spinner,
                EXPERIENCE_LABELS
        );

        spinner.setContentDescription(
                exerciseName + " experience"
        );

        LinearLayout.LayoutParams spinnerParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(54)
                );

        spinnerParams.topMargin = dp(12);

        card.addView(
                spinner,
                spinnerParams
        );

        assessment.experienceSpinner =
                spinner;

        // =================================
        // CONDITIONAL BEGINNER QUESTION
        // =================================

        LinearLayout abilityPanel =
                new LinearLayout(this);

        abilityPanel.setOrientation(
                LinearLayout.VERTICAL
        );

        abilityPanel.setVisibility(
                View.GONE
        );

        card.addView(
                abilityPanel,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                )
        );

        assessment.abilityPanel =
                abilityPanel;

        // Divider.

        View divider =
                new View(this);

        divider.setBackgroundColor(
                color(R.color.fitx_surface_alt)
        );

        LinearLayout.LayoutParams dividerParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(1)
                );

        dividerParams.topMargin = dp(12);
        dividerParams.bottomMargin = dp(14);

        abilityPanel.addView(
                divider,
                dividerParams
        );

        // Additional question.

        TextView question =
                new TextView(this);

        question.setText(
                beginnerQuestion
        );

        question.setTextSize(14);

        question.setTextColor(
                color(R.color.fitx_text_primary)
        );

        abilityPanel.addView(
                question
        );

        // Yes / No / Not sure.

        RadioGroup radioGroup =
                new RadioGroup(this);

        radioGroup.setOrientation(
                RadioGroup.VERTICAL
        );

        LinearLayout.LayoutParams radioParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        radioParams.topMargin = dp(8);

        abilityPanel.addView(
                radioGroup,
                radioParams
        );

        assessment.abilityGroup =
                radioGroup;

        assessment.radioIds =
                new int[ABILITY_LABELS.length];

        for (int i = 0;
             i < ABILITY_LABELS.length;
             i++) {

            RadioButton button =
                    new RadioButton(this);

            int radioId =
                    View.generateViewId();

            button.setId(radioId);

            button.setText(
                    ABILITY_LABELS[i]
            );

            button.setTextSize(14);

            button.setTextColor(
                    color(
                            R.color.fitx_text_primary
                    )
            );

            button.setMinHeight(
                    dp(44)
            );

            int[][] states = {

                    new int[]{
                            android.R.attr.state_checked
                    },

                    new int[]{
                            -android.R.attr.state_checked
                    }
            };

            int[] colors = {

                    color(R.color.fitx_green),

                    color(R.color.fitx_text_muted)
            };

            button.setButtonTintList(
                    new ColorStateList(
                            states,
                            colors
                    )
            );

            radioGroup.addView(
                    button,
                    new RadioGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    )
            );

            assessment.radioIds[i] =
                    radioId;
        }

        // Show the extra question only for
        // users selecting Beginner.

        spinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        updateAbilityVisibility(
                                assessment
                        );
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {

                        abilityPanel.setVisibility(
                                View.GONE
                        );
                    }
                }
        );

        return assessment;
    }

    // =====================================
    // CONDITIONAL QUESTION VISIBILITY
    // =====================================

    private void updateAbilityVisibility(
            ExerciseAssessment assessment) {

        boolean beginner =
                FitnessPreferences.BEGINNER.equals(
                        assessment.getExperience()
                );

        assessment.abilityPanel.setVisibility(
                beginner
                        ? View.VISIBLE
                        : View.GONE
        );
    }

    // =====================================
    // DESIGN 3 DROPDOWN STYLING
    // =====================================

    private void configureSpinner(
            Spinner spinner,
            String[] options) {

        ArrayAdapter<String> adapter =
                new ArrayAdapter<String>(
                        this,
                        android.R.layout.simple_spinner_item,
                        options
                ) {

                    @Override
                    public View getView(
                            int position,
                            View convertView,
                            ViewGroup parent) {

                        TextView text =
                                (TextView) super.getView(
                                        position,
                                        convertView,
                                        parent
                                );

                        text.setTextSize(15);

                        text.setTextColor(
                                color(
                                        position == 0
                                                ? R.color.fitx_text_muted
                                                : R.color.fitx_green
                                )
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
                                        position,
                                        convertView,
                                        parent
                                );

                        text.setTextSize(15);

                        text.setMinHeight(dp(48));

                        text.setTextColor(
                                color(
                                        position == 0
                                                ? R.color.fitx_text_muted
                                                : R.color.fitx_text_primary
                                )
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
                        color(R.color.fitx_card)
                )
        );

        spinner.setBackgroundTintList(
                ColorStateList.valueOf(
                        color(R.color.fitx_green)
                )
        );

        spinner.setSelection(0);
    }

    // =====================================
    // NEXT AND BACK NAVIGATION
    // =====================================

    private void setupNavigation() {

        nextButton.setOnClickListener(
                view -> handleNext()
        );

        backButton.setOnClickListener(
                view -> handleBack()
        );

        getOnBackPressedDispatcher()
                .addCallback(
                        this,
                        new OnBackPressedCallback(true) {

                            @Override
                            public void handleOnBackPressed() {

                                handleBack();
                            }
                        }
                );
    }

    // =====================================
    // DISPLAY CURRENT STEP(screen)
    // =====================================

    private void showStep(int step) {

        currentStep = step;

        profileStep.setVisibility(
                step == STEP_PROFILE
                        ? View.VISIBLE
                        : View.GONE
        );

        bodyStep.setVisibility(
                step == STEP_BODY
                        ? View.VISIBLE
                        : View.GONE
        );

        fitnessStep.setVisibility(
                step == STEP_FITNESS
                        ? View.VISIBLE
                        : View.GONE
        );

        scheduleStep.setVisibility(
                step == STEP_SCHEDULE
                        ? View.VISIBLE
                        : View.GONE
        );

        stepText.setText(
                "Step " + (step + 1) + " of 4"
        );

        progressBar.setMax(4);

        progressBar.setProgress(step + 1);

        backButton.setVisibility(
                step == STEP_PROFILE
                        ? View.GONE
                        : View.VISIBLE
        );

        nextButton.setText(
                step == STEP_SCHEDULE
                        ? "Get Started"
                        : "Next"
        );

        nextButton.setEnabled(!saving);

        nextButton.setAlpha(saving ? 0.5f : 1f);

        if (step == STEP_SCHEDULE) {

            updateScheduleDisplay();
        }

        findViewById(R.id.onboardingRoot)
                .requestFocus();

        scrollView.post(
                () -> scrollView.scrollTo(0, 0)
        );
    }

    private void handleBack() {

        if (saving) {
            return;
        }

        hideKeyboard();

        if (currentStep > STEP_PROFILE) {

            showStep(currentStep - 1);

        } else {

            // Exit onboarding without marking it complete.

            finish();
        }
    }

    private void handleNext() {

        if (saving) {
            return;
        }

        if (currentStep == STEP_PROFILE) {

            if (!validateUsername()) {
                return;
            }

            hideKeyboard();

            showStep(STEP_BODY);

        } else if (currentStep == STEP_BODY) {

            if (!validateBodyDetails()) {
                return;
            }

            hideKeyboard();

            showStep(STEP_FITNESS);

        } else if (currentStep == STEP_FITNESS) {

            if (!validateAssessment(squatAssessment)
                    || !validateAssessment(pushupAssessment)
                    || !validateAssessment(plankAssessment)) {

                return;
            }

            hideKeyboard();

            showStep(STEP_SCHEDULE);

        } else if (currentStep == STEP_SCHEDULE) {

            if (!validateWorkoutSchedule()) {
                return;
            }

            finishOnboarding();
        }
    }

    // =====================================
    // USERNAME VALIDATION
    // =====================================

    private boolean validateUsername() {

        String username =
                usernameInput.getText()
                        .toString();

        String validationError =
                UsernameValidator.validate(
                        username
                );

        if (validationError != null) {

            usernameInput.setError(
                    validationError
            );

            usernameInput.requestFocus();

            return false;
        }

        usernameInput.setError(null);

        return true;
    }

    // =====================================
    // HEIGHT VALIDATION
    // =====================================

    private Float readHeight() {

        String value =
                heightInput.getText()
                        .toString()
                        .trim();

        // Zero means height was not supplied.

        if (value.isEmpty()) {

            heightInput.setError(null);

            return 0f;
        }

        try {

            float height =
                    Float.parseFloat(
                            value.replace(',', '.')
                    );

            if (Float.isNaN(height)
                    || Float.isInfinite(height)
                    || height < 50f
                    || height > 250f) {

                heightInput.setError(
                        "Enter a height between 50 and 250 cm, or leave it blank."
                );

                heightInput.requestFocus();

                return null;
            }

            heightInput.setError(null);

            return height;

        } catch (NumberFormatException exception) {

            heightInput.setError(
                    "Enter a valid height in cm."
            );

            heightInput.requestFocus();

            return null;
        }
    }

    // =====================================
    // BODY DETAILS VALIDATION
    // =====================================

    private boolean validateBodyDetails() {

        if (readHeight() == null) {

            return false;
        }

        if (weightSpinner.getSelectedItemPosition()
                <= 0) {

            showMessage(
                    "Select a weight range or Prefer not to say."
            );

            weightSpinner.requestFocus();

            return false;
        }

        return true;
    }

    // =====================================
    // EXERCISE QUESTION VALIDATION
    // =====================================

    private boolean validateAssessment(
            ExerciseAssessment assessment) {

        String experience =
                assessment.getExperience();

        if (FitnessPreferences.NOT_SET.equals(
                experience
        )) {

            showMessage(
                    "Select your experience for "
                            + assessment.name + "."
            );

            return false;
        }

        if (FitnessPreferences.BEGINNER.equals(
                experience
        )

                && FitnessPreferences.NOT_SET.equals(
                assessment.getAbility()
        )) {

            showMessage(
                    "Answer the beginner question for "
                            + assessment.name + "."
            );

            return false;
        }

        return true;
    }

    // =====================================
    // SAVE COMPLETED ONBOARDING
    // =====================================

    private void finishOnboarding() {

        if (saving) {
            return;
        }

        // =====================================
        // REVALIDATE USERNAME
        // =====================================

        if (!UsernameValidator.isValid(
                usernameInput.getText().toString())) {

            showStep(STEP_PROFILE);

            validateUsername();

            return;
        }

        // =====================================
        // REVALIDATE PHYSICAL DETAILS
        // =====================================

        Float height = readHeight();

        if (height == null
                || weightSpinner.getSelectedItemPosition() <= 0) {

            showStep(STEP_BODY);

            validateBodyDetails();

            return;
        }

        // =====================================
        // REVALIDATE FITNESS ASSESSMENT
        // =====================================

        if (!validateAssessment(squatAssessment)
                || !validateAssessment(pushupAssessment)
                || !validateAssessment(plankAssessment)) {

            showStep(STEP_FITNESS);

            return;
        }

        // =====================================
        // REVALIDATE WORKOUT SCHEDULE
        // =====================================

        if (!validateWorkoutSchedule()) {

            showStep(STEP_SCHEDULE);

            return;
        }

        saving = true;

        nextButton.setEnabled(false);

        nextButton.setAlpha(0.5f);

        updateScheduleDisplay();

        // =====================================
        // SAVE FITNESS INFORMATION
        // =====================================

        String weightId =
                FitnessPreferences.getWeightId(
                        weightSpinner.getSelectedItemPosition()
                );

        boolean fitnessSaved =
                FitnessPreferences.saveFitnessSurvey(

                        this,

                        height,

                        weightId,

                        squatAssessment.getExperience(),

                        pushupAssessment.getExperience(),

                        plankAssessment.getExperience(),

                        squatAssessment.getAbility(),

                        pushupAssessment.getAbility(),

                        plankAssessment.getAbility()
                );

        if (!fitnessSaved) {

            handleSaveError();

            return;
        }



        // SAVE ACCOUNT-SPECIFIC PROFILE INFORMATION

        boolean profileSaved =
                UserStorage.getPreferences(
                                this,
                                "fitx_profile"
                        )
                        .edit()
                        .putString(
                                "username",
                                usernameInput.getText().toString()
                        )
                        .commit();
        if (!profileSaved) {

            handleSaveError();

            return;
        }

        // =====================================
        // SAVE INITIAL WORKOUT WINDOW
        // =====================================

        boolean scheduleSaved =
                DailyGoalsPreferences.saveInitialWorkoutWindow(

                        this,

                        selectedStart,

                        selectedEnd,

                        remindersCheckBox.isChecked()
                );

        if (!scheduleSaved) {

            handleSaveError();

            return;
        }

        // =====================================
        // MARK ONBOARDING COMPLETE
        // =====================================

        // Only mark onboarding complete when
        // all required information has been saved.

        if (!OnboardingPreferences.markCompleted(this)) {

            handleSaveError();

            return;
        }

        hideKeyboard();

        // =====================================
        // REQUEST NOTIFICATION PERMISSION
        // =====================================

        if (remindersCheckBox.isChecked()

                && Build.VERSION.SDK_INT >= 33

                && ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(

                    this,

                    new String[]{
                            Manifest.permission.POST_NOTIFICATIONS
                    },

                    NOTIFICATION_REQUEST
            );

            return;
        }

        openHomeAfterOnboarding();
    }
    // =====================================
// NOTIFICATION PERMISSION RESULT
// =====================================

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == NOTIFICATION_REQUEST) {

            boolean granted =
                    grantResults.length > 0

                            && grantResults[0]
                            == PackageManager.PERMISSION_GRANTED;

            if (!granted) {

                showMessage(
                        "You can enable notifications later in Settings."
                );
            }

            // Notification permission is optional.
            // Denying it must not block onboarding.

            openHomeAfterOnboarding();
        }
    }

// =====================================
// COMPLETE ONBOARDING AND OPEN HOME
// =====================================

    private void openHomeAfterOnboarding() {

        DailyReminderScheduler.refresh(this);

        showMessage("Welcome to FitX!");

        Intent intent =
                new Intent(
                        this,
                        MainActivity.class
                );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }
    private void handleSaveError() {

        saving = false;

        nextButton.setEnabled(true);

        nextButton.setAlpha(1f);

        updateScheduleDisplay();

        showMessage(
                "Unable to save your information. Please try again."
        );
    }

    // =====================================
    // SAVE TEMPORARY SCREEN STATE
    // =====================================

    @Override

    protected void onSaveInstanceState(Bundle outState) {

        outState.putInt(
                "current_step",
                currentStep
        );

        outState.putString(
                "username",
                usernameInput.getText().toString()
        );

        outState.putString(
                "height",
                heightInput.getText().toString()
        );

        outState.putInt(
                "weight",
                weightSpinner.getSelectedItemPosition()
        );

        saveAssessment(
                outState,
                "squat",
                squatAssessment
        );

        saveAssessment(
                outState,
                "pushup",
                pushupAssessment
        );

        saveAssessment(
                outState,
                "plank",
                plankAssessment
        );

        // Preserve the selected workout schedule.

        outState.putInt(
                "schedule_start",
                selectedStart
        );

        outState.putInt(
                "schedule_end",
                selectedEnd
        );

        outState.putBoolean(
                "schedule_reminders",
                remindersCheckBox.isChecked()
        );

        super.onSaveInstanceState(outState);
    }

    private void saveAssessment(
            Bundle state,
            String prefix,
            ExerciseAssessment assessment) {

        state.putInt(
                prefix + "_experience",
                assessment.experienceSpinner
                        .getSelectedItemPosition()
        );

        state.putInt(
                prefix + "_ability",
                assessment.getSelectedAbilityIndex()
        );
    }

    // =====================================
    // RESTORE TEMPORARY SCREEN STATE
    // =====================================

    private void restoreState(Bundle state) {

        currentStep = Math.max(

                STEP_PROFILE,

                Math.min(
                        STEP_SCHEDULE,
                        state.getInt(
                                "current_step",
                                STEP_PROFILE
                        )
                )
        );

        usernameInput.setText(
                state.getString("username", "")
        );

        heightInput.setText(
                state.getString("height", "")
        );

        weightSpinner.setSelection(
                state.getInt("weight", 0)
        );

        restoreAssessment(
                state,
                "squat",
                squatAssessment
        );

        restoreAssessment(
                state,
                "pushup",
                pushupAssessment
        );

        restoreAssessment(
                state,
                "plank",
                plankAssessment
        );

        if (!DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            selectedStart =
                    state.getInt("schedule_start", -1);

            selectedEnd =
                    state.getInt("schedule_end", -1);

            remindersCheckBox.setChecked(
                    state.getBoolean(
                            "schedule_reminders",
                            true
                    )
            );

        } else {

            selectedStart =
                    DailyGoalsPreferences.getStartTime(this);

            selectedEnd =
                    DailyGoalsPreferences.getEndTime(this);

            remindersCheckBox.setChecked(
                    DailyGoalsPreferences
                            .areRemindersEnabled(this)
            );
        }
    }

    private void restoreAssessment(
            Bundle state,
            String prefix,
            ExerciseAssessment assessment) {

        assessment.experienceSpinner.setSelection(
                state.getInt(
                        prefix + "_experience",
                        0
                )
        );

        int abilityIndex =
                state.getInt(
                        prefix + "_ability",
                        -1
                );

        if (abilityIndex >= 0

                && abilityIndex
                < assessment.radioIds.length) {

            assessment.abilityGroup.check(
                    assessment.radioIds[
                            abilityIndex
                            ]
            );
        }

        updateAbilityVisibility(
                assessment
        );
    }

    // =====================================
    // SYSTEM WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(
                        R.id.onboardingRoot
                ),

                (view, insets) -> {

                    Insets bars =
                            insets.getInsets(
                                    WindowInsetsCompat.Type
                                            .systemBars()
                            );

                    Insets keyboard =
                            insets.getInsets(
                                    WindowInsetsCompat.Type
                                            .ime()
                            );

                    view.setPadding(
                            bars.left,
                            bars.top,
                            bars.right,
                            Math.max(
                                    bars.bottom,
                                    keyboard.bottom
                            )
                    );

                    return insets;
                }
        );

        ViewCompat.requestApplyInsets(
                findViewById(
                        R.id.onboardingRoot
                )
        );
    }

    // =====================================
    // UTILITY METHODS
    // =====================================

    private void hideKeyboard() {

        View focusedView =
                getCurrentFocus();

        if (focusedView != null) {

            InputMethodManager manager =
                    (InputMethodManager)
                            getSystemService(
                                    INPUT_METHOD_SERVICE
                            );

            if (manager != null) {

                manager.hideSoftInputFromWindow(
                        focusedView.getWindowToken(),
                        0
                );
            }

            focusedView.clearFocus();
        }
    }

    private void showMessage(String message) {

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_SHORT
        ).show();
    }

    private int color(int resourceId) {

        return ContextCompat.getColor(
                this,
                resourceId
        );
    }

    private int dp(float value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    // =====================================
    // EXERCISE ASSESSMENT MODEL
    // =====================================

    private static class ExerciseAssessment {

        String name;

        Spinner experienceSpinner;

        RadioGroup abilityGroup;

        LinearLayout abilityPanel;

        int[] radioIds;

        String getExperience() {

            int position =
                    experienceSpinner
                            .getSelectedItemPosition();

            if (position < 0

                    || position
                    >= EXPERIENCE_VALUES.length) {

                return FitnessPreferences.NOT_SET;
            }

            return EXPERIENCE_VALUES[position];
        }

        int getSelectedAbilityIndex() {

            int selectedId =
                    abilityGroup
                            .getCheckedRadioButtonId();

            for (int i = 0;
                 i < radioIds.length;
                 i++) {

                if (radioIds[i] == selectedId) {

                    return i;
                }
            }

            return -1;
        }

        String getAbility() {

            // Intermediate and Pro users
            // do not need the extra question.

            if (!FitnessPreferences.BEGINNER.equals(
                    getExperience()
            )) {

                return FitnessPreferences.NOT_ASKED;
            }

            int index =
                    getSelectedAbilityIndex();

            if (index < 0) {

                return FitnessPreferences.NOT_SET;
            }

            return ABILITY_VALUES[index];
        }
    }
    @Override
    protected void onDestroy() {

        if (activeTimePicker != null) {

            activeTimePicker.dismiss();

            activeTimePicker = null;
        }

        super.onDestroy();
    }
}
