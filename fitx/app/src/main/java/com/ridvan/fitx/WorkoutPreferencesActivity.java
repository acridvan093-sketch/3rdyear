package com.ridvan.fitx;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class WorkoutPreferencesActivity
        extends AppCompatActivity {

    // Rest settings.

    private RadioGroup restRadioGroup;

    private TextView restSelectionSummary;

    // Fitness assessment.

    private TextView squatExperienceText;
    private TextView pushupExperienceText;
    private TextView plankExperienceText;

    // Readiness settings.

    private View readinessSection;
    private View standardPushupReadinessRow;
    private View advancedPlankReadinessRow;

    private CheckBox standardPushupReady;
    private CheckBox advancedPlankReady;

    // Maintenance targets.

    private View maintenanceTargetsSection;

    private EditText maintenanceSquatInput;
    private EditText maintenancePushupInput;
    private EditText maintenancePlankInput;

    private TextView maintenanceTargetsHint;

    private Button saveMaintenanceTargets;

    private boolean refreshingViews = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(
                R.layout.activity_workout_preferences
        );

        bindViews();

        setupRestSetting();

        setupReadinessSettings();

        setupMaintenanceSettings();

        refreshFitnessExperience();

        refreshProgressionSettings(true);

        setupWindowInsets();
    }

    // =====================================
    // BIND VIEWS
    // =====================================

    private void bindViews() {

        restRadioGroup =
                findViewById(R.id.restRadioGroup);

        restSelectionSummary =
                findViewById(R.id.restSelectionSummary);

        squatExperienceText =
                findViewById(R.id.squatExperienceText);

        pushupExperienceText =
                findViewById(R.id.pushupExperienceText);

        plankExperienceText =
                findViewById(R.id.plankExperienceText);

        readinessSection =
                findViewById(R.id.readinessSection);

        standardPushupReadinessRow =
                findViewById(
                        R.id.standardPushupReadinessRow
                );

        advancedPlankReadinessRow =
                findViewById(
                        R.id.advancedPlankReadinessRow
                );

        standardPushupReady =
                findViewById(R.id.standardPushupReady);

        advancedPlankReady =
                findViewById(R.id.advancedPlankReady);

        maintenanceTargetsSection =
                findViewById(
                        R.id.maintenanceTargetsSection
                );

        maintenanceSquatInput =
                findViewById(R.id.maintenanceSquatInput);

        maintenancePushupInput =
                findViewById(R.id.maintenancePushupInput);

        maintenancePlankInput =
                findViewById(R.id.maintenancePlankInput);

        maintenanceTargetsHint =
                findViewById(R.id.maintenanceTargetsHint);

        saveMaintenanceTargets =
                findViewById(R.id.saveMaintenanceTargets);

        findViewById(R.id.preferencesBackButton)
                .setOnClickListener(view -> finish());

        findViewById(R.id.reassessFitnessRow)
                .setOnClickListener(view ->

                        FitnessSettingsDialogs
                                .showFitnessDialog(

                                        this,

                                        () -> {

                                            refreshFitnessExperience();

                                            refreshProgressionSettings(
                                                    false
                                            );
                                        }
                                )
                );
    }

    // =====================================
    // REST DURATION
    // =====================================

    private void setupRestSetting() {

        int savedSeconds =
                FitXPreferences
                        .getRestDurationSeconds(this);

        restRadioGroup.check(
                getRestRadioId(savedSeconds)
        );

        updateRestSummary(savedSeconds);

        restRadioGroup.setOnCheckedChangeListener(

                (group, checkedId) -> {

                    int seconds =
                            getRestSeconds(checkedId);

                    if (seconds <= 0) {

                        return;
                    }

                    FitXPreferences
                            .setRestDurationSeconds(

                                    this,

                                    seconds
                            );

                    updateRestSummary(seconds);
                }
        );
    }

    private int getRestRadioId(int seconds) {

        switch (seconds) {

            case 15:
                return R.id.radioRest15;

            case 30:
                return R.id.radioRest30;

            case 45:
                return R.id.radioRest45;

            case 60:
                return R.id.radioRest60;

            default:
                return R.id.radioRest20;
        }
    }

    private int getRestSeconds(int checkedId) {

        if (checkedId == R.id.radioRest15) {

            return 15;
        }

        if (checkedId == R.id.radioRest20) {

            return 20;
        }

        if (checkedId == R.id.radioRest30) {

            return 30;
        }

        if (checkedId == R.id.radioRest45) {

            return 45;
        }

        if (checkedId == R.id.radioRest60) {

            return 60;
        }

        return -1;
    }

    private void updateRestSummary(int seconds) {

        restSelectionSummary.setText(

                "Selected: " + seconds + " seconds"
        );
    }

    // =====================================
    // FITNESS EXPERIENCE
    // =====================================

    private void refreshFitnessExperience() {

        squatExperienceText.setText(

                FitnessPreferences.getExperienceLabel(

                        this,

                        FitnessPreferences.SQUAT
                )
        );

        pushupExperienceText.setText(

                FitnessPreferences.getExperienceLabel(

                        this,

                        FitnessPreferences.PUSHUP
                )
        );

        plankExperienceText.setText(

                FitnessPreferences.getExperienceLabel(

                        this,

                        FitnessPreferences.PLANK
                )
        );
    }

    // =====================================
    // READINESS SETTINGS
    // =====================================

    private void setupReadinessSettings() {

        standardPushupReady.setOnCheckedChangeListener(

                (buttonView, checked) -> {

                    if (refreshingViews) {

                        return;
                    }

                    if (WorkoutPlanManager.getCurrentLevel(this)

                            < WorkoutPlanManager
                            .PUSHUP_TRANSITION_LEVEL) {

                        refreshProgressionSettings(false);

                        return;
                    }

                    boolean saved =
                            WorkoutPlanManager
                                    .setStandardPushupReady(

                                            this,

                                            checked
                                    );

                    showReadinessResult(saved);
                }
        );

        advancedPlankReady.setOnCheckedChangeListener(

                (buttonView, checked) -> {

                    if (refreshingViews) {

                        return;
                    }

                    if (WorkoutPlanManager.getCurrentLevel(this)

                            < WorkoutPlanManager
                            .ADVANCED_PLANK_LEVEL) {

                        refreshProgressionSettings(false);

                        return;
                    }

                    boolean saved =
                            WorkoutPlanManager
                                    .setAdvancedPlankReady(

                                            this,

                                            checked
                                    );

                    showReadinessResult(saved);
                }
        );
    }

    private void showReadinessResult(boolean saved) {

        Toast.makeText(

                this,

                saved

                        ? "Readiness saved for your next unlocked workout"

                        : "Unable to save readiness",

                Toast.LENGTH_SHORT

        ).show();

        refreshProgressionSettings(false);
    }

    // =====================================
    // REFRESH LEVEL-BASED SETTINGS
    // =====================================

    private void refreshProgressionSettings(
            boolean reloadTargets) {

        refreshingViews = true;

        try {

            long level =
                    WorkoutPlanManager
                            .getCurrentLevel(this);

            boolean maintenance =
                    level >= WorkoutPlanManager
                            .MAINTENANCE_LEVEL;

            boolean pushupUnlocked =

                    level >= WorkoutPlanManager
                            .PUSHUP_TRANSITION_LEVEL &&

                            !maintenance;

            boolean plankUnlocked =

                    level >= WorkoutPlanManager
                            .ADVANCED_PLANK_LEVEL &&

                            !maintenance;

            readinessSection.setVisibility(

                    pushupUnlocked || plankUnlocked

                            ? View.VISIBLE

                            : View.GONE
            );

            standardPushupReadinessRow.setVisibility(

                    pushupUnlocked

                            ? View.VISIBLE

                            : View.GONE
            );

            advancedPlankReadinessRow.setVisibility(

                    plankUnlocked

                            ? View.VISIBLE

                            : View.GONE
            );

            standardPushupReady.setChecked(

                    WorkoutPlanManager
                            .isStandardPushupReady(this)
            );

            advancedPlankReady.setChecked(

                    WorkoutPlanManager
                            .isAdvancedPlankReady(this)
            );

            maintenanceTargetsSection.setVisibility(

                    maintenance

                            ? View.VISIBLE

                            : View.GONE
            );

            if (maintenance && reloadTargets) {

                loadMaintenanceTargets();
            }

        } finally {

            refreshingViews = false;
        }
    }

    // =====================================
    // MAINTENANCE TARGET SETTINGS
    // =====================================

    private void setupMaintenanceSettings() {

        saveMaintenanceTargets.setOnClickListener(

                view -> saveMaintenanceTargets()
        );
    }

    private void loadMaintenanceTargets() {

        // Read configured targets, including
        // changes intended for the following day.

        android.content.SharedPreferences preferences =
                getSharedPreferences(

                        "fitx_workout_plans",

                        MODE_PRIVATE
                );

        maintenanceSquatInput.setText(

                String.valueOf(

                        preferences.getInt(

                                "maintenance_target_squat",

                                WorkoutPlanManager.MAX_DAILY_SQUATS
                        )
                )
        );

        maintenancePushupInput.setText(

                String.valueOf(

                        preferences.getInt(

                                "maintenance_target_pushup",

                                WorkoutPlanManager.MAX_DAILY_PUSHUPS
                        )
                )
        );

        maintenancePlankInput.setText(

                String.valueOf(

                        preferences.getInt(

                                "maintenance_target_plank",

                                WorkoutPlanManager.MAX_DAILY_PLANK_SECONDS
                        )
                )
        );

        updateMaintenanceHint();
    }

    private void updateMaintenanceHint() {

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(this);

        if (WorkoutPlanManager.isActivePlan(this, plan)) {

            maintenanceTargetsHint.setText(

                    "Today's workout is locked. Changes apply "

                            + "to your next Daily Quest."
            );

        } else {

            maintenanceTargetsHint.setText(

                    "Choose targets you can sustain comfortably. "

                            + "Changes apply to the next unlocked workout."
            );
        }
    }

    private int readPositiveNumber(EditText input) {

        try {

            return Integer.parseInt(

                    input.getText().toString().trim()
            );

        } catch (NumberFormatException exception) {

            return -1;
        }
    }

    private void saveMaintenanceTargets() {

        if (!WorkoutPlanManager
                .isMaintenanceUnlocked(this)) {

            return;
        }

        int squats =
                readPositiveNumber(
                        maintenanceSquatInput
                );

        int pushups =
                readPositiveNumber(
                        maintenancePushupInput
                );

        int plank =
                readPositiveNumber(
                        maintenancePlankInput
                );

        boolean valid = true;

        if (squats < 1 ||

                squats > WorkoutPlanManager
                        .MAX_DAILY_SQUATS) {

            maintenanceSquatInput.setError(
                    "Enter 1 to 100"
            );

            valid = false;
        }

        if (pushups < 1 ||

                pushups > WorkoutPlanManager
                        .MAX_DAILY_PUSHUPS) {

            maintenancePushupInput.setError(
                    "Enter 1 to 100"
            );

            valid = false;
        }

        if (plank < 1 ||

                plank > WorkoutPlanManager
                        .MAX_DAILY_PLANK_SECONDS) {

            maintenancePlankInput.setError(
                    "Enter 1 to 180 seconds"
            );

            valid = false;
        }

        if (!valid) {

            return;
        }

        boolean saved =
                WorkoutPlanManager.setMaintenanceTargets(

                        this,

                        squats,

                        pushups,

                        plank
                );

        Toast.makeText(

                this,

                saved

                        ? "Maintenance targets saved"

                        : "Unable to save maintenance targets",

                Toast.LENGTH_SHORT

        ).show();

        if (saved) {

            maintenanceSquatInput.clearFocus();

            maintenancePushupInput.clearFocus();

            maintenancePlankInput.clearFocus();

            updateMaintenanceHint();
        }
    }

    // =====================================
    // ACTIVITY RESUME
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        refreshFitnessExperience();

        refreshProgressionSettings(false);
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(

                findViewById(R.id.preferencesRoot),

                (view, insets) -> {

                    Insets bars = insets.getInsets(

                            WindowInsetsCompat.Type.systemBars()
                    );

                    view.setPadding(

                            bars.left,

                            bars.top,

                            bars.right,

                            bars.bottom
                    );

                    return insets;
                }
        );
    }
}