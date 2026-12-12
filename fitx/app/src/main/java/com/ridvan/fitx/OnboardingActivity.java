package com.ridvan.fitx;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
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
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.Calendar;

public class OnboardingActivity extends AppCompatActivity {

    // =====================================
    // DESIGN 4 ONBOARDING STEPS
    // =====================================

    private static final int STEP_PROFILE = 0;
    private static final int STEP_HEIGHT = 1;
    private static final int STEP_WEIGHT = 2;
    private static final int STEP_FITNESS = 3;
    private static final int STEP_SCHEDULE = 4;

    private static final int TOTAL_STEPS = 5;

    private static final int NOTIFICATION_REQUEST = 302;

    private int currentStep = STEP_PROFILE;

    // =====================================
    // FITNESS LEVEL OPTIONS
    // =====================================

    private static final String[] FITNESS_LEVELS = {
            "Beginner",
            "Intermediate",
            "Pro"
    };

    // -1 means no fitness level selected.

    private int selectedLevel = -1;

    // =====================================
    // SCREEN CONTAINERS
    // =====================================

    private View profileStep;
    private View heightStep;
    private View weightStep;
    private View fitnessStep;
    private View scheduleStep;

    private ScrollView scrollView;

    // =====================================
    // NAVIGATION
    // =====================================

    private TextView stepText;
    private TextView nextButton;
    private TextView backButton;

    private ProgressBar progressBar;

    // =====================================
    // PROFILE AND BODY DETAILS
    // =====================================

    private EditText usernameInput;
    private EditText heightInput;

    private Spinner weightSpinner;

    // =====================================
    // FITNESS ASSESSMENT
    // =====================================

    private TextView exerciseLabel;
    private TextView exerciseQuestion;

    private LinearLayout exerciseContainer;

    // =====================================
    // WORKOUT SCHEDULE
    // =====================================

    private Button startTimeButton;
    private Button endTimeButton;

    private TextView windowSummary;
    private TextView windowError;

    private CheckBox remindersCheckBox;

    private TimePickerDialog activeTimePicker;

    private int selectedStart = -1;
    private int selectedEnd = -1;

    // =====================================
    // ACCOUNT AND ACTIVITY STATE
    // =====================================

    private boolean saving = false;
    private boolean navigating = false;

    private boolean awaitingNotificationPermission = false;

    private String onboardingUid;

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            openAuthentication();

            return;
        }

        onboardingUid = user.getUid();

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_onboarding);

        initializeViews();

        setupWeightSpinner();

        setupWorkoutSchedule();

        setupNavigation();

        setupWindowInsets();

        if (savedInstanceState != null
                && onboardingUid.equals(
                savedInstanceState.getString(
                        "onboarding_uid"
                )
        )) {

            restoreState(savedInstanceState);

        } else {

            loadExistingUsername();
        }

        showStep(currentStep);
    }

    // =====================================
    // INITIALIZE XML VIEWS
    // =====================================

    private void initializeViews() {

        profileStep =
                findViewById(R.id.onboardingProfileStep);

        heightStep =
                findViewById(R.id.onboardingBodyStep);

        weightStep =
                findViewById(R.id.onboardingWeightStep);

        fitnessStep =
                findViewById(R.id.onboardingFitnessStep);

        scheduleStep =
                findViewById(R.id.onboardingScheduleStep);

        scrollView =
                findViewById(R.id.onboardingScroll);

        stepText =
                findViewById(R.id.onboardingStepText);

        progressBar =
                findViewById(R.id.onboardingProgress);

        nextButton =
                findViewById(R.id.onboardingNext);

        backButton =
                findViewById(R.id.onboardingBack);

        usernameInput =
                findViewById(R.id.onboardingUsername);

        heightInput =
                findViewById(R.id.onboardingHeight);

        weightSpinner =
                findViewById(R.id.onboardingWeight);

        exerciseLabel =
                findViewById(R.id.onboardingExerciseLabel);

        exerciseQuestion =
                findViewById(R.id.onboardingExerciseQuestion);

        exerciseContainer =
                findViewById(R.id.onboardingExerciseContainer);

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

        // Screen state is restored manually.

        usernameInput.setSaveEnabled(false);
        heightInput.setSaveEnabled(false);
        weightSpinner.setSaveEnabled(false);
        remindersCheckBox.setSaveEnabled(false);
    }

    // =====================================
    // ACCOUNT OWNERSHIP
    // =====================================

    private boolean isCurrentAccount() {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && onboardingUid != null
                && onboardingUid.equals(user.getUid());
    }

    // =====================================
    // LOAD EXISTING USERNAME
    // =====================================

    private void loadExistingUsername() {

        String username =
                UserStorage.getPreferences(
                        this,
                        "fitx_profile"
                ).getString(
                        "username",
                        ""
                );

        usernameInput.setText(username);
    }

    // =====================================
    // DESIGN 4 WEIGHT DROPDOWN
    // =====================================

    private void setupWeightSpinner() {

        ArrayAdapter<String> adapter =
                new ArrayAdapter<String>(
                        this,
                        android.R.layout.simple_spinner_item,
                        FitnessPreferences.getWeightOptions()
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

                        text.setTextSize(16);

                        text.setTextColor(
                                color(
                                        position == 0
                                                ? R.color.fitx_text_muted
                                                : R.color.fitx_text_primary
                                )
                        );

                        text.setText(
                                getItem(position) + "  ▾"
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

        weightSpinner.setAdapter(adapter);

        weightSpinner.setPopupBackgroundDrawable(
                new ColorDrawable(
                        color(R.color.fitx_card)
                )
        );

        weightSpinner.setBackgroundTintList(null);

        weightSpinner.setSelection(0);
    }

    // =====================================
    // DISPLAY CURRENT ONBOARDING STEP
    // =====================================

    private void showStep(int step) {

        currentStep = Math.max(
                STEP_PROFILE,
                Math.min(STEP_SCHEDULE, step)
        );

        profileStep.setVisibility(
                currentStep == STEP_PROFILE
                        ? View.VISIBLE
                        : View.GONE
        );

        heightStep.setVisibility(
                currentStep == STEP_HEIGHT
                        ? View.VISIBLE
                        : View.GONE
        );

        weightStep.setVisibility(
                currentStep == STEP_WEIGHT
                        ? View.VISIBLE
                        : View.GONE
        );

        fitnessStep.setVisibility(
                currentStep == STEP_FITNESS
                        ? View.VISIBLE
                        : View.GONE
        );

        scheduleStep.setVisibility(
                currentStep == STEP_SCHEDULE
                        ? View.VISIBLE
                        : View.GONE
        );

        stepText.setText(
                "Step "
                        + (currentStep + 1)
                        + " of "
                        + TOTAL_STEPS
        );

        progressBar.setMax(TOTAL_STEPS);

        progressBar.setProgress(currentStep + 1);

        if (currentStep == STEP_FITNESS) {

            displayFitnessQuestion();
        }

        if (currentStep == STEP_SCHEDULE) {

            updateScheduleDisplay();
        }

        updateNavigation();

        findViewById(R.id.onboardingRoot)
                .requestFocus();

        scrollView.post(
                () -> scrollView.scrollTo(0, 0)
        );
    }

    // =====================================
    // SINGLE FITNESS ASSESSMENT
    // =====================================

    private void displayFitnessQuestion() {

        exerciseLabel.setText(
                "Fitness level"
        );

        exerciseQuestion.setText(
                "How comfortable are you with squats, "
                        + "push-ups and planks?"
        );

        exerciseContainer.removeAllViews();

        RadioGroup group = new RadioGroup(this);

        group.setOrientation(
                RadioGroup.VERTICAL
        );

        group.setSaveEnabled(false);

        exerciseContainer.addView(
                group,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                )
        );

        RadioButton[] cards =
                new RadioButton[FITNESS_LEVELS.length];

        for (int i = 0;
             i < FITNESS_LEVELS.length;
             i++) {

            RadioButton card =
                    new RadioButton(this);

            card.setId(
                    View.generateViewId()
            );

            card.setSaveEnabled(false);

            card.setText(
                    FITNESS_LEVELS[i]
            );

            card.setTextSize(17);

            card.setTypeface(
                    Typeface.create(
                            "sans-serif-medium",
                            Typeface.NORMAL
                    )
            );

            card.setGravity(
                    Gravity.CENTER_VERTICAL
            );

            card.setMinHeight(
                    dp(72)
            );

            card.setButtonDrawable(
                    (Drawable) null
            );

            card.setEnabled(!saving);

            RadioGroup.LayoutParams params =
                    new RadioGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );

            if (i > 0) {

                params.topMargin = dp(14);
            }

            group.addView(card, params);

            cards[i] = card;

            styleFitnessCard(
                    card,
                    selectedLevel == i
            );
        }

        // Restore previously selected fitness level.

        if (selectedLevel >= 0
                && selectedLevel < cards.length) {

            group.check(
                    cards[selectedLevel].getId()
            );
        }

        group.setOnCheckedChangeListener(
                (radioGroup, checkedId) -> {

                    if (saving || navigating) {

                        return;
                    }

                    int newSelection = -1;

                    for (int i = 0;
                         i < cards.length;
                         i++) {

                        boolean checked =
                                cards[i].getId()
                                        == checkedId;

                        styleFitnessCard(
                                cards[i],
                                checked
                        );

                        if (checked) {

                            newSelection = i;
                        }
                    }

                    selectedLevel = newSelection;

                    updateNavigation();
                }
        );
    }

    // =====================================
    // DESIGN 4 GLASS SELECTION CARDS
    // =====================================

    private void styleFitnessCard(
            RadioButton card,
            boolean selected) {

        card.setBackgroundResource(
                selected
                        ? R.drawable.bg_design4_glass_selected
                        : R.drawable.bg_fitx_glass_card
        );

        card.setBackgroundTintList(null);

        card.setTextColor(
                color(
                        selected
                                ? R.color.fitx_green
                                : R.color.fitx_text_primary
                )
        );

        Drawable indicator =
                ContextCompat.getDrawable(
                        this,
                        selected
                                ? R.drawable.bg_design4_mission_checked
                                : R.drawable.bg_design4_mission_unchecked
                );

        if (indicator != null) {

            indicator = indicator.mutate();

            indicator.setBounds(
                    0,
                    0,
                    dp(24),
                    dp(24)
            );
        }

        card.setCompoundDrawablesRelative(
                null,
                null,
                indicator,
                null
        );

        card.setCompoundDrawablePadding(
                dp(12)
        );

        card.setPadding(
                dp(20),
                dp(16),
                dp(20),
                dp(16)
        );
    }

    // =====================================
    // NAVIGATION LISTENERS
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
    // UPDATE NAVIGATION BUTTONS
    // =====================================

    private void updateNavigation() {

        backButton.setVisibility(
                currentStep == STEP_PROFILE
                        ? View.GONE
                        : View.VISIBLE
        );

        backButton.setEnabled(
                !saving && !navigating
        );

        backButton.setAlpha(
                backButton.isEnabled()
                        ? 1f
                        : 0.5f
        );

        nextButton.setText(
                currentStep == STEP_SCHEDULE
                        ? "Get Started"
                        : "Continue"
        );

        boolean enabled =
                !saving && !navigating;

        if (currentStep == STEP_FITNESS) {

            enabled = enabled
                    && selectedLevel >= 0
                    && selectedLevel < FITNESS_LEVELS.length;
        }

        if (currentStep == STEP_SCHEDULE) {

            enabled = enabled
                    && DailyGoalsPreferences.isValidWindow(
                    selectedStart,
                    selectedEnd
            );
        }

        nextButton.setEnabled(enabled);

        nextButton.setAlpha(
                enabled ? 1f : 0.5f
        );
    }

    // =====================================
    // BACK NAVIGATION
    // =====================================

    private void handleBack() {

        if (saving || navigating) {

            return;
        }

        hideKeyboard();

        if (currentStep > STEP_PROFILE) {

            showStep(currentStep - 1);

        } else {

            finish();
        }
    }

    // =====================================
    // CONTINUE NAVIGATION
    // =====================================

    private void handleNext() {

        if (saving || navigating) {

            return;
        }

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        switch (currentStep) {

            case STEP_PROFILE:

                if (!validateUsername()) {

                    return;
                }

                break;

            case STEP_HEIGHT:

                if (readHeight() == null) {

                    return;
                }

                break;

            case STEP_WEIGHT:

                if (!validateWeight()) {

                    return;
                }

                break;

            case STEP_FITNESS:

                if (selectedLevel < 0
                        || selectedLevel >= FITNESS_LEVELS.length) {

                    showMessage(
                            "Select your fitness level."
                    );

                    return;
                }

                break;

            case STEP_SCHEDULE:

                if (validateWorkoutSchedule()) {

                    finishOnboarding();
                }

                return;
        }

        hideKeyboard();

        showStep(currentStep + 1);
    }

    // =====================================
    // USERNAME VALIDATION
    // =====================================

    private boolean validateUsername() {

        String username =
                usernameInput.getText()
                        .toString();

        String error =
                UsernameValidator.validate(
                        username
                );

        if (error != null) {

            usernameInput.setError(error);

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

        // Zero means height was not provided.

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
                        "Enter a height between 50 and 250 cm, "
                                + "or leave it blank."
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
    // WEIGHT VALIDATION
    // =====================================

    private boolean validateWeight() {

        if (weightSpinner.getSelectedItemPosition()
                <= 0) {

            showMessage(
                    "Select a weight range or Prefer not to say."
            );

            return false;
        }

        return true;
    }

    // =====================================
    // FITNESS EXPERIENCE MAPPING
    // =====================================

    private String getExperience() {

        switch (selectedLevel) {

            case 0:
            case 1:

                return FitnessPreferences.BEGINNER;

            case 2:

                return FitnessPreferences.INTERMEDIATE;

            default:

                return FitnessPreferences.NOT_SET;
        }
    }

    // =====================================
    // FITNESS ABILITY MAPPING
    // =====================================

    private String getAbility(boolean isSquat) {

        switch (selectedLevel) {

            // BEGINNER

            case 0:

                // Use the reduced squat track instead
                // of the unavailable alternative track.

                if (isSquat) {

                    return FitnessPreferences.UNSURE;
                }

                return FitnessPreferences.NO;

            // INTERMEDIATE

            case 1:

                return FitnessPreferences.YES;

            // PRO

            case 2:

                return FitnessPreferences.NOT_ASKED;

            default:

                return FitnessPreferences.NOT_SET;
        }
    }

    // =====================================
    // WORKOUT SCHEDULE INITIALIZATION
    // =====================================

    private void setupWorkoutSchedule() {

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            loadSavedSchedule();
        }

        startTimeButton.setOnClickListener(
                view -> openScheduleTimePicker(true)
        );

        endTimeButton.setOnClickListener(
                view -> openScheduleTimePicker(false)
        );
    }

    // =====================================
    // LOAD EXISTING WORKOUT WINDOW
    // =====================================

    private void loadSavedSchedule() {

        selectedStart =
                DailyGoalsPreferences.getStartTime(this);

        selectedEnd =
                DailyGoalsPreferences.getEndTime(this);

        remindersCheckBox.setChecked(
                DailyGoalsPreferences
                        .areRemindersEnabled(this)
        );
    }

    // =====================================
    // WORKOUT TIME PICKER
    // =====================================

    private void openScheduleTimePicker(
            boolean isStart) {

        if (saving || navigating) {

            return;
        }

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            showMessage(
                    "Your workout window is already saved."
            );

            return;
        }

        if (!isStart && selectedStart < 0) {

            showMessage(
                    "Select your start time first."
            );

            return;
        }

        int selected =
                isStart
                        ? selectedStart
                        : selectedEnd;

        if (selected < 0) {

            if (isStart) {

                Calendar now =
                        Calendar.getInstance();

                selected = Math.min(
                        now.get(Calendar.HOUR_OF_DAY)
                                * 60
                                + now.get(Calendar.MINUTE),
                        1438
                );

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

        activeTimePicker =
                new TimePickerDialog(
                        this,
                        R.style.FitXTimePickerTheme,

                        (picker, hour, minute) -> {

                            int time =
                                    hour * 60 + minute;

                            if (isStart) {

                                if (time >= 1439) {

                                    showMessage(
                                            "Choose a start time "
                                                    + "before 11:59 PM."
                                    );

                                    return;
                                }

                                selectedStart = time;

                                if (!DailyGoalsPreferences
                                        .isValidWindow(
                                                selectedStart,
                                                selectedEnd
                                        )) {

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
    // UPDATE WORKOUT SCHEDULE DISPLAY
    // =====================================

    private void updateScheduleDisplay() {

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

        remindersCheckBox.setEnabled(
                !saving && !alreadySaved
        );

        startTimeButton.setAlpha(
                startTimeButton.isEnabled()
                        ? 1f
                        : 0.5f
        );

        endTimeButton.setAlpha(
                endTimeButton.isEnabled()
                        ? 1f
                        : 0.5f
        );

        if (selectedStart < 0
                || selectedEnd < 0) {

            windowSummary.setText(
                    "Select your workout times"
            );

            windowError.setVisibility(
                    View.GONE
            );

        } else if (!DailyGoalsPreferences
                .isValidWindow(
                        selectedStart,
                        selectedEnd
                )) {

            windowSummary.setText(
                    "Invalid workout window"
            );

            windowError.setText(
                    "End time must be later than start time "
                            + "and no more than 5 hours after it."
            );

            windowError.setVisibility(
                    View.VISIBLE
            );

        } else {

            windowSummary.setText(
                    "Workout window: "
                            + DailyGoalsPreferences.formatDuration(
                            selectedEnd - selectedStart
                    )
            );

            windowError.setVisibility(
                    View.GONE
            );
        }

        updateNavigation();
    }

    // =====================================
    // WORKOUT SCHEDULE VALIDATION
    // =====================================

    private boolean validateWorkoutSchedule() {

        if (!DailyGoalsPreferences.isValidWindow(
                selectedStart,
                selectedEnd
        )) {

            showMessage(
                    "Select a valid workout window "
                            + "of up to 5 hours."
            );

            return false;
        }

        return true;
    }

    // =====================================
    // SAVE COMPLETED ONBOARDING
    // =====================================

    private void finishOnboarding() {

        if (saving || navigating) {

            return;
        }

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        // Validate username.

        if (!UsernameValidator.isValid(
                usernameInput.getText().toString()
        )) {

            showStep(STEP_PROFILE);

            validateUsername();

            return;
        }

        // Validate height.

        Float height = readHeight();

        if (height == null) {

            showStep(STEP_HEIGHT);

            readHeight();

            return;
        }

        // Validate weight.

        if (!validateWeight()) {

            showStep(STEP_WEIGHT);

            return;
        }

        // Validate overall fitness level.

        if (selectedLevel < 0
                || selectedLevel >= FITNESS_LEVELS.length) {

            showStep(STEP_FITNESS);

            showMessage(
                    "Select your fitness level."
            );

            return;
        }

        // Validate workout schedule.

        if (!validateWorkoutSchedule()) {

            showStep(STEP_SCHEDULE);

            return;
        }

        saving = true;

        updateScheduleDisplay();

        // =====================================
        // SAVE FITNESS DETAILS
        // =====================================

        String weightId =
                FitnessPreferences.getWeightId(
                        weightSpinner
                                .getSelectedItemPosition()
                );

        String experience =
                getExperience();

        boolean fitnessSaved =
                FitnessPreferences.saveFitnessSurvey(

                        this,

                        height,

                        weightId,

                        experience,

                        experience,

                        experience,

                        getAbility(true),

                        getAbility(false),

                        getAbility(false)
                );

        if (!fitnessSaved) {

            handleSaveError();

            return;
        }

        // =====================================
        // SAVE ACCOUNT PROFILE
        // =====================================

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        boolean profileSaved =
                UserStorage.getPreferences(
                                this,
                                "fitx_profile"
                        )
                        .edit()
                        .putString(
                                "username",
                                usernameInput.getText()
                                        .toString()
                        )
                        .commit();

        if (!profileSaved) {

            handleSaveError();

            return;
        }

        // =====================================
        // SAVE WORKOUT SCHEDULE
        // =====================================

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        boolean scheduleSaved =
                DailyGoalsPreferences
                        .hasConfiguredWorkoutWindow(this)

                        || DailyGoalsPreferences
                        .saveInitialWorkoutWindow(

                                this,

                                selectedStart,

                                selectedEnd,

                                remindersCheckBox
                                        .isChecked()
                        );

        if (!scheduleSaved) {

            handleSaveError();

            return;
        }

        // =====================================
        // MARK ONBOARDING COMPLETE
        // =====================================

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        if (!OnboardingPreferences.markCompleted(this)) {

            handleSaveError();

            return;
        }

        hideKeyboard();

        requestNotificationPermission();
    }

    // =====================================
    // SAVE ERROR
    // =====================================

    private void handleSaveError() {

        saving = false;

        updateScheduleDisplay();

        showMessage(
                "Unable to save your information. "
                        + "Please try again."
        );
    }

    // =====================================
    // NOTIFICATION PERMISSION
    // =====================================

    private void requestNotificationPermission() {

        if (remindersCheckBox.isChecked()

                && Build.VERSION.SDK_INT >= 33

                && ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            awaitingNotificationPermission = true;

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

        if (requestCode != NOTIFICATION_REQUEST) {

            return;
        }

        awaitingNotificationPermission = false;

        boolean granted =
                grantResults.length > 0

                        && grantResults[0]
                        == PackageManager.PERMISSION_GRANTED;

        if (!granted) {

            showMessage(
                    "You can enable notifications later."
            );
        }

        // Notification permission is optional.

        openHomeAfterOnboarding();
    }

    // =====================================
    // OPEN HOME AFTER ONBOARDING
    // =====================================

    private void openHomeAfterOnboarding() {

        if (navigating
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        if (!isCurrentAccount()) {

            openAuthentication();

            return;
        }

        navigating = true;

        DailyReminderScheduler.refresh(this);

        showMessage(
                "Welcome to FitX!"
        );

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

    // =====================================
    // RETURN TO AUTHENTICATION
    // =====================================

    private void openAuthentication() {

        if (navigating) {

            return;
        }

        navigating = true;

        Intent intent =
                new Intent(
                        this,
                        AuthActivity.class
                );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }

    // =====================================
    // SAVE TEMPORARY SCREEN STATE
    // =====================================

    @Override
    protected void onSaveInstanceState(
            Bundle outState) {

        if (usernameInput != null) {

            outState.putString(
                    "onboarding_uid",
                    onboardingUid
            );

            outState.putInt(
                    "design4_step_v2",
                    currentStep
            );

            outState.putString(
                    "username",
                    usernameInput.getText()
                            .toString()
            );

            outState.putString(
                    "height",
                    heightInput.getText()
                            .toString()
            );

            outState.putInt(
                    "weight",
                    weightSpinner
                            .getSelectedItemPosition()
            );

            outState.putInt(
                    "design4_fitness_level",
                    selectedLevel
            );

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

            outState.putBoolean(
                    "awaiting_notification_permission",
                    awaitingNotificationPermission
            );
        }

        super.onSaveInstanceState(outState);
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
                                "design4_step_v2",
                                STEP_PROFILE
                        )
                )
        );

        usernameInput.setText(
                state.getString(
                        "username",
                        ""
                )
        );

        heightInput.setText(
                state.getString(
                        "height",
                        ""
                )
        );

        int weightIndex =
                state.getInt(
                        "weight",
                        0
                );

        if (weightIndex >= 0
                && weightIndex < weightSpinner.getCount()) {

            weightSpinner.setSelection(
                    weightIndex
            );
        }

        selectedLevel =
                state.getInt(
                        "design4_fitness_level",
                        -1
                );

        if (selectedLevel < 0
                || selectedLevel >= FITNESS_LEVELS.length) {

            selectedLevel = -1;
        }

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            loadSavedSchedule();

        } else {

            selectedStart =
                    state.getInt(
                            "schedule_start",
                            -1
                    );

            selectedEnd =
                    state.getInt(
                            "schedule_end",
                            -1
                    );

            remindersCheckBox.setChecked(
                    state.getBoolean(
                            "schedule_reminders",
                            true
                    )
            );
        }

        awaitingNotificationPermission =
                state.getBoolean(
                        "awaiting_notification_permission",
                        false
                );

        saving = awaitingNotificationPermission;
    }

    // =====================================
    // SYSTEM WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        View root =
                findViewById(
                        R.id.onboardingRoot
                );

        ViewCompat.setOnApplyWindowInsetsListener(

                root,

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

        ViewCompat.requestApplyInsets(root);
    }

    // =====================================
    // HIDE KEYBOARD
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

    // =====================================
    // TOAST MESSAGE
    // =====================================

    private void showMessage(String message) {

        Toast.makeText(

                this,

                message,

                Toast.LENGTH_SHORT

        ).show();
    }

    // =====================================
    // COLOR UTILITY
    // =====================================

    private int color(int resourceId) {

        return ContextCompat.getColor(
                this,
                resourceId
        );
    }

    // =====================================
    // DP UTILITY
    // =====================================

    private int dp(float value) {

        return Math.round(
                value
                        * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    // =====================================
    // ACTIVITY CLEANUP
    // =====================================

    @Override
    protected void onDestroy() {

        if (activeTimePicker != null) {

            activeTimePicker.dismiss();

            activeTimePicker = null;
        }

        super.onDestroy();
    }
}