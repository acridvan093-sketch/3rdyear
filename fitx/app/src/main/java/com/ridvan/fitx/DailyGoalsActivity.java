package com.ridvan.fitx;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class DailyGoalsActivity extends AppCompatActivity {

    private static final int NOTIFICATION_REQUEST = 301;

    private int selectedStart;
    private int selectedEnd;

    private Button startTimeButton;
    private Button endTimeButton;
    private Button saveGoalsButton;

    private View regularSchedulePanel;
    private View maintenanceSchedulePanel;

    private TextView windowSummary;
    private TextView windowError;
    private TextView permissionStatus;
    private TextView reminderDescription;
    private TextView rewardDescription;

    private CheckBox remindersCheckBox;

    private TimePickerDialog activeTimePicker;

    private boolean lastEditAllowed;
    private boolean maintenanceMode;

    private final Handler uiHandler =
            new Handler(Looper.getMainLooper());

    private final Runnable restrictionTicker =
            new Runnable() {

                @Override
                public void run() {

                    refreshScheduleRestriction();

                    uiHandler.postDelayed(
                            this,
                            1000L
                    );
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_daily_goals);

        startTimeButton =
                findViewById(R.id.startTimeButton);

        endTimeButton =
                findViewById(R.id.endTimeButton);

        saveGoalsButton =
                findViewById(R.id.saveGoalsButton);

        regularSchedulePanel =
                findViewById(R.id.regularSchedulePanel);

        maintenanceSchedulePanel =
                findViewById(R.id.maintenanceSchedulePanel);

        windowSummary =
                findViewById(R.id.windowSummary);

        windowError =
                findViewById(R.id.windowError);

        permissionStatus =
                findViewById(R.id.notificationPermissionStatus);

        reminderDescription =
                findViewById(R.id.reminderDescription);

        rewardDescription =
                findViewById(R.id.rewardDescription);

        remindersCheckBox =
                findViewById(R.id.remindersCheckBox);

        findViewById(R.id.goalsBackButton)
                .setOnClickListener(view -> finish());

        maintenanceMode =
                DailyGoalsPreferences.isMaintenanceMode(this);

        loadSavedWorkoutWindow();

        lastEditAllowed =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        remindersCheckBox.setChecked(
                DailyGoalsPreferences
                        .areRemindersEnabled(this)
        );

        startTimeButton.setOnClickListener(
                view -> openTimePicker(true)
        );

        endTimeButton.setOnClickListener(
                view -> openTimePicker(false)
        );

        saveGoalsButton.setOnClickListener(
                view -> saveDailyGoals()
        );

        remindersCheckBox.setOnCheckedChangeListener(
                (buttonView, checked) ->
                        updateTimeDisplay()
        );

        updateTimeDisplay();
        updateNotificationStatus();
        setupWindowInsets();
    }

    // =====================================
    // LOAD SETTINGS
    // =====================================

    private void loadSavedWorkoutWindow() {

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            selectedStart =
                    DailyGoalsPreferences.getStartTime(this);

            selectedEnd =
                    DailyGoalsPreferences.getEndTime(this);

        } else {

            selectedStart = -1;

            selectedEnd = -1;
        }
    }

    // =====================================
    // REFRESH SCHEDULE RESTRICTION
    // =====================================

    private void refreshScheduleRestriction() {

        boolean newMaintenance =
                DailyGoalsPreferences
                        .isMaintenanceMode(this);

        boolean canEdit =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        if (canEdit != lastEditAllowed ||

                newMaintenance != maintenanceMode) {

            lastEditAllowed = canEdit;

            maintenanceMode = newMaintenance;

            if (!canEdit) {

                loadSavedWorkoutWindow();

                if (activeTimePicker != null &&

                        activeTimePicker.isShowing()) {

                    activeTimePicker.dismiss();
                }
            }

            updateTimeDisplay();
        }
    }

    // =====================================
    // TIME PICKER
    // =====================================

    private void openTimePicker(boolean isStart) {

        if (!DailyGoalsPreferences
                .canEditWorkoutWindow(this)) {

            showScheduleLockedMessage();

            return;
        }

        if (!isStart && selectedStart < 0) {

            Toast.makeText(
                    this,
                    "Select your start time first.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        int selected =
                isStart ? selectedStart : selectedEnd;

        if (selected < 0) {

            if (isStart) {

                java.util.Calendar now =
                        java.util.Calendar.getInstance();

                selected = Math.min(

                        now.get(java.util.Calendar.HOUR_OF_DAY)
                                * 60

                                + now.get(java.util.Calendar.MINUTE),

                        1438
                );

            } else {

                selected = Math.min(
                        selectedStart + 60,
                        1439
                );
            }
        }

        activeTimePicker = new TimePickerDialog(

                this,

                R.style.FitXTimePickerTheme,

                (picker, hour, minute) -> {

                    if (!DailyGoalsPreferences
                            .canEditWorkoutWindow(this)) {

                        loadSavedWorkoutWindow();

                        showScheduleLockedMessage();

                        updateTimeDisplay();

                        return;
                    }

                    int time = hour * 60 + minute;

                    if (isStart) {

                        if (time >= 1439) {

                            Toast.makeText(
                                    this,
                                    "Choose a start time before 11:59 PM.",
                                    Toast.LENGTH_SHORT
                            ).show();

                            return;
                        }

                        selectedStart = time;

                        if (!DailyGoalsPreferences.isValidWindow(
                                selectedStart,
                                selectedEnd)) {

                            selectedEnd = -1;
                        }

                    } else {

                        selectedEnd = time;
                    }

                    updateTimeDisplay();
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
    private void showScheduleLockedMessage() {

        Toast.makeText(

                this,

                DailyGoalsPreferences
                        .getWorkoutWindowEditHint(this),

                Toast.LENGTH_SHORT

        ).show();
    }

    // =====================================
    // DISPLAY SETTINGS
    // =====================================

    private void updateTimeDisplay() {

        maintenanceMode =
                DailyGoalsPreferences.isMaintenanceMode(this);

        regularSchedulePanel.setVisibility(
                maintenanceMode
                        ? View.GONE
                        : View.VISIBLE
        );

        maintenanceSchedulePanel.setVisibility(
                maintenanceMode
                        ? View.VISIBLE
                        : View.GONE
        );

        boolean reminderChanged =
                remindersCheckBox.isChecked()

                        != DailyGoalsPreferences
                        .areRemindersEnabled(this);

        // =====================================
        // MAINTENANCE MODE
        // =====================================

        if (maintenanceMode) {

            reminderDescription.setText(

                    "One optional daily reminder at "

                            + DailyGoalsPreferences.formatTime(
                            DailyGoalsPreferences
                                    .getStartTime(this)
                    )

                            + ". You can complete your workout "
                            + "at any time before midnight."
            );

            rewardDescription.setText(

                    "Complete all daily targets: +25 XP and 1 trophy."

                            + "\n\nPartial workouts save your progress "
                            + "but do not award XP or trophies."

                            + "\n\nDaily progress resets at midnight."
            );

            saveGoalsButton.setText(
                    "Save Reminder Settings"
            );

            saveGoalsButton.setEnabled(reminderChanged);

            saveGoalsButton.setAlpha(
                    reminderChanged ? 1f : 0.5f
            );

            return;
        }

        // =====================================
        // REGULAR DAILY QUEST
        // =====================================

        boolean configured =
                DailyGoalsPreferences
                        .hasConfiguredWorkoutWindow(this);

        boolean canEdit =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        if (!canEdit) {

            loadSavedWorkoutWindow();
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

        startTimeButton.setEnabled(canEdit);

        endTimeButton.setEnabled(
                canEdit && selectedStart >= 0
        );

        startTimeButton.setAlpha(
                canEdit ? 1f : 0.5f
        );

        endTimeButton.setAlpha(
                endTimeButton.isEnabled() ? 1f : 0.5f
        );

        // =====================================
        // VALIDATION
        // =====================================

        boolean valid =
                DailyGoalsPreferences.isValidWindow(
                        selectedStart,
                        selectedEnd
                );

        boolean canSave =
                canEdit ? valid : reminderChanged;

        saveGoalsButton.setEnabled(canSave);

        saveGoalsButton.setAlpha(
                canSave ? 1f : 0.5f
        );

        if (!configured) {

            saveGoalsButton.setText(
                    "Save Workout Schedule"
            );

        } else {

            saveGoalsButton.setText(
                    canEdit
                            ? "Save Changes"
                            : "Save Reminder Settings"
            );
        }

        if (valid) {

            windowSummary.setText(

                    "Workout window: "

                            + DailyGoalsPreferences.formatDuration(
                            selectedEnd - selectedStart
                    )
            );

        } else if (selectedStart < 0 || selectedEnd < 0) {

            windowSummary.setText(
                    "Select your preferred workout times"
            );

        } else {

            windowSummary.setText(
                    "Invalid workout window"
            );
        }

        // =====================================
        // SCHEDULE STATUS MESSAGE
        // =====================================

        if (!canEdit) {

            windowError.setText(
                    DailyGoalsPreferences
                            .getWorkoutWindowEditHint(this)
            );

            windowError.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_text_secondary
                    )
            );

        } else if (selectedStart < 0 || selectedEnd < 0) {

            windowError.setText(
                    "Select both a start time and an end time."
            );

            windowError.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_text_secondary
                    )
            );

        } else if (!valid) {

            windowError.setText(

                    "End time must be later than start time "
                            + "and no more than 5 hours after it."
            );

            windowError.setTextColor(0xFFFF6B6B);

        } else if (!configured) {

            windowError.setText(

                    "Your first workout schedule "
                            + "will apply immediately."
            );

            windowError.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_green
                    )
            );

        } else {

            windowError.setText(

                    "Schedule unlocked. Changes apply "
                            + "to your next Daily Quest."
            );

            windowError.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_green
                    )
            );
        }

        // =====================================
        // REMINDER INFORMATION
        // =====================================

        reminderDescription.setText(

                "• 15 minutes before your workout begins"

                        + "\n\n• When your workout window starts"

                        + "\n\n• 1 hour before your deadline "

                        + "(for windows longer than 1 hour)"
        );

        // =====================================
        // REWARD INFORMATION
        // =====================================

        rewardDescription.setText(

                "Within your time window: +25 XP and 1 trophy"

                        + "\n\nOutside your time window: +20 XP "

                        + "and 0.5 trophy"

                        + "\n\nYou can still complete your quest "

                        + "before midnight and maintain your streak."
        );
    }

    // =====================================
    // SAVE SETTINGS
    // =====================================

    private void saveDailyGoals() {

        boolean canEdit =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        if (!maintenanceMode && canEdit) {

            if (!DailyGoalsPreferences.saveWorkoutWindow(

                    this,

                    selectedStart,

                    selectedEnd)) {

                Toast.makeText(

                        this,

                        "Unable to save workout window",

                        Toast.LENGTH_SHORT

                ).show();

                updateTimeDisplay();

                return;
            }
        }

        DailyGoalsPreferences.setRemindersEnabled(

                this,

                remindersCheckBox.isChecked()
        );

        DailyReminderScheduler.refresh(this);

        Toast.makeText(

                this,

                "Daily Goals saved",

                Toast.LENGTH_SHORT

        ).show();

        updateTimeDisplay();

        if (remindersCheckBox.isChecked() &&

                Build.VERSION.SDK_INT >= 33 &&

                ContextCompat.checkSelfPermission(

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

        } else {

            finish();
        }
    }

    // =====================================
    // NOTIFICATION PERMISSION
    // =====================================

    private void updateNotificationStatus() {

        if (Build.VERSION.SDK_INT < 33) {

            permissionStatus.setText(

                    "Notification permission is managed by Android."
            );

            return;
        }

        boolean allowed =
                ContextCompat.checkSelfPermission(

                        this,

                        Manifest.permission.POST_NOTIFICATIONS

                ) == PackageManager.PERMISSION_GRANTED;

        permissionStatus.setText(

                allowed

                        ? "Notification permission granted"

                        : "Notification permission is required "

                          + "to display workout reminders."
        );
    }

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
                    grantResults.length > 0 &&

                            grantResults[0] ==
                                    PackageManager.PERMISSION_GRANTED;

            if (!granted) {

                Toast.makeText(

                        this,

                        "Enable FitX notifications in Android Settings.",

                        Toast.LENGTH_LONG

                ).show();
            }

            updateNotificationStatus();
        }
    }

    @Override
    protected void onResume() {

        super.onResume();

        refreshScheduleRestriction();

        updateTimeDisplay();

        updateNotificationStatus();

        uiHandler.removeCallbacks(restrictionTicker);

        uiHandler.postDelayed(
                restrictionTicker,
                1000L
        );
    }

    @Override
    protected void onPause() {

        uiHandler.removeCallbacks(restrictionTicker);

        super.onPause();
    }

    @Override
    protected void onDestroy() {

        uiHandler.removeCallbacksAndMessages(null);

        if (activeTimePicker != null) {

            activeTimePicker.dismiss();
        }

        super.onDestroy();
    }

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(

                findViewById(R.id.goalsRoot),

                (view, insets) -> {

                    Insets bars =
                            insets.getInsets(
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