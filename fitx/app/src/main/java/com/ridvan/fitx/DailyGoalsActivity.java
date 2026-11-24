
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

    private TextView windowSummary;
    private TextView windowError;
    private TextView permissionStatus;

    private CheckBox remindersCheckBox;

    private TimePickerDialog activeTimePicker;

    private boolean lastEditAllowed;

    // =====================================
    // SCHEDULE RESTRICTION REFRESH
    // =====================================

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

    // =====================================
    // ACTIVITY INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_daily_goals);

        startTimeButton = findViewById(
                R.id.startTimeButton
        );

        endTimeButton = findViewById(
                R.id.endTimeButton
        );

        saveGoalsButton = findViewById(
                R.id.saveGoalsButton
        );

        windowSummary = findViewById(
                R.id.windowSummary
        );

        windowError = findViewById(
                R.id.windowError
        );

        permissionStatus = findViewById(
                R.id.notificationPermissionStatus
        );

        remindersCheckBox = findViewById(
                R.id.remindersCheckBox
        );

        findViewById(R.id.goalsBackButton)
                .setOnClickListener(view -> finish());

        // Load saved workout schedule.

        loadSavedWorkoutWindow();

        // Load saved reminder preference.

        remindersCheckBox.setChecked(
                DailyGoalsPreferences
                        .areRemindersEnabled(this)
        );

        lastEditAllowed =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        // Start time selector.

        startTimeButton.setOnClickListener(
                view -> openTimePicker(true)
        );

        // End time selector.

        endTimeButton.setOnClickListener(
                view -> openTimePicker(false)
        );

        // Save selected settings.

        saveGoalsButton.setOnClickListener(
                view -> saveDailyGoals()
        );

        // Update save button when reminder
        // preference changes.

        remindersCheckBox.setOnCheckedChangeListener(
                (buttonView, isChecked) ->
                        updateTimeDisplay()
        );

        updateTimeDisplay();
        updateNotificationStatus();
        setupWindowInsets();
    }

    // =====================================
    // LOAD SAVED WORKOUT WINDOW
    // =====================================

    private void loadSavedWorkoutWindow() {

        selectedStart =
                DailyGoalsPreferences
                        .getStartTime(this);

        selectedEnd =
                DailyGoalsPreferences
                        .getEndTime(this);
    }

    // =====================================
    // REFRESH SCHEDULE RESTRICTION
    // =====================================

    private void refreshScheduleRestriction() {

        boolean canEdit =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        if (canEdit != lastEditAllowed) {

            lastEditAllowed = canEdit;

            // Discard unsaved schedule changes
            // if the next Daily Quest has started.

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
    // FITX DESIGN 3 TIME PICKER
    // =====================================

    private void openTimePicker(boolean isStart) {

        // Prevent opening a time picker
        // before today's quest is completed.

        if (!DailyGoalsPreferences
                .canEditWorkoutWindow(this)) {

            showScheduleLockedMessage();

            updateTimeDisplay();

            return;
        }

        int selected = isStart
                ? selectedStart
                : selectedEnd;

        int hour = selected / 60;

        int minute = selected % 60;

        activeTimePicker =
                new TimePickerDialog(

                        this,

                        R.style.FitXTimePickerTheme,

                        (picker, pickedHour, pickedMinute) -> {

                            // Check again in case midnight
                            // passed while the picker was open.

                            if (!DailyGoalsPreferences
                                    .canEditWorkoutWindow(this)) {

                                loadSavedWorkoutWindow();

                                showScheduleLockedMessage();

                                updateTimeDisplay();

                                return;
                            }

                            int newTime =
                                    pickedHour * 60
                                            + pickedMinute;

                            if (isStart) {

                                selectedStart = newTime;

                            } else {

                                selectedEnd = newTime;
                            }

                            updateTimeDisplay();
                        },

                        hour,

                        minute,

                        false
                );

        activeTimePicker.setOnDismissListener(
                dialog -> activeTimePicker = null
        );

        activeTimePicker.show();
    }

    // =====================================
    // SCHEDULE LOCKED MESSAGE
    // =====================================

    private void showScheduleLockedMessage() {

        Toast.makeText(
                this,
                "Complete today's Daily Quest "
                        + "to change your workout window.",
                Toast.LENGTH_SHORT
        ).show();
    }

    // =====================================
    // UPDATE SELECTED TIMES
    // =====================================

    private void updateTimeDisplay() {

        boolean canEdit =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        // Always display the saved schedule
        // when editing is locked.

        if (!canEdit) {

            loadSavedWorkoutWindow();
        }

        startTimeButton.setText(
                DailyGoalsPreferences.formatTime(
                        selectedStart
                )
        );

        endTimeButton.setText(
                DailyGoalsPreferences.formatTime(
                        selectedEnd
                )
        );

        // Enable or disable time selectors.

        startTimeButton.setEnabled(canEdit);

        endTimeButton.setEnabled(canEdit);

        startTimeButton.setAlpha(
                canEdit ? 1f : 0.5f
        );

        endTimeButton.setAlpha(
                canEdit ? 1f : 0.5f
        );

        // Validate the maximum 5-hour window.

        boolean valid =
                DailyGoalsPreferences.isValidWindow(
                        selectedStart,
                        selectedEnd
                );

        // Check whether reminder preference
        // has been changed.

        boolean reminderChanged =
                remindersCheckBox.isChecked()
                        != DailyGoalsPreferences
                        .areRemindersEnabled(this);

        // While locked, allow saving only
        // notification preference changes.

        boolean canSave = canEdit
                ? valid
                : reminderChanged;

        saveGoalsButton.setEnabled(canSave);

        saveGoalsButton.setAlpha(
                canSave ? 1f : 0.5f
        );

        saveGoalsButton.setText(
                canEdit
                        ? "Save Changes"
                        : "Save Reminder Settings"
        );

        // =====================================
        // DISPLAY WORKOUT WINDOW
        // =====================================

        if (valid) {

            int duration =
                    selectedEnd - selectedStart;

            windowSummary.setText(
                    "Workout window: "
                            + DailyGoalsPreferences
                            .formatDuration(duration)
            );

        } else {

            windowSummary.setText(
                    "Invalid workout window"
            );
        }

        // =====================================
        // DISPLAY LOCK HINT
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

            windowError.setVisibility(View.VISIBLE);

            return;
        }

        // =====================================
        // DISPLAY VALIDATION ERROR
        // =====================================

        if (!valid) {

            windowError.setText(
                    "End time must be later than start time "
                            + "and no more than 5 hours after it."
            );

            windowError.setTextColor(
                    0xFFFF6B6B
            );

            windowError.setVisibility(View.VISIBLE);

            return;
        }

        // =====================================
        // DISPLAY UNLOCKED HINT
        // =====================================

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

        windowError.setVisibility(View.VISIBLE);
    }

    // =====================================
    // SAVE DAILY GOALS
    // =====================================

    private void saveDailyGoals() {

        boolean canEdit =
                DailyGoalsPreferences
                        .canEditWorkoutWindow(this);

        // Only save the workout window
        // if today's quest is completed.

        if (canEdit) {

            boolean saved =
                    DailyGoalsPreferences
                            .saveWorkoutWindow(
                                    this,
                                    selectedStart,
                                    selectedEnd
                            );

            if (!saved) {

                if (!DailyGoalsPreferences
                        .canEditWorkoutWindow(this)) {

                    showScheduleLockedMessage();

                } else {

                    Toast.makeText(
                            this,
                            "Please select a valid workout window",
                            Toast.LENGTH_SHORT
                    ).show();
                }

                updateTimeDisplay();

                return;
            }

        } else {

            // Restore the original schedule.
            // No schedule changes are saved.

            loadSavedWorkoutWindow();
        }

        // Reminder preferences remain independent
        // of the Daily Quest completion restriction.

        DailyGoalsPreferences.setRemindersEnabled(
                this,
                remindersCheckBox.isChecked()
        );

        // Preserve existing notification scheduling.

        DailyReminderScheduler.refresh(this);

        Toast.makeText(
                this,
                canEdit
                        ? "Daily Goals saved"
                        : "Reminder settings saved",
                Toast.LENGTH_SHORT
        ).show();

        updateTimeDisplay();

        // Request notification permission
        // on Android 13 and newer.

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
    // NOTIFICATION PERMISSION STATUS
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

                Toast.makeText(
                        this,
                        "Enable FitX notifications in Android "
                                + "Settings to receive reminders.",
                        Toast.LENGTH_LONG
                ).show();
            }

            updateNotificationStatus();
        }
    }

    // =====================================
    // ACTIVITY RESUME
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        refreshScheduleRestriction();

        updateTimeDisplay();

        updateNotificationStatus();

        uiHandler.removeCallbacks(
                restrictionTicker
        );

        uiHandler.postDelayed(
                restrictionTicker,
                1000L
        );
    }

    // =====================================
    // ACTIVITY PAUSE
    // =====================================

    @Override
    protected void onPause() {

        uiHandler.removeCallbacks(
                restrictionTicker
        );

        super.onPause();
    }

    // =====================================
    // ACTIVITY DESTROY
    // =====================================

    @Override
    protected void onDestroy() {

        uiHandler.removeCallbacks(
                restrictionTicker
        );

        if (activeTimePicker != null) {

            activeTimePicker.dismiss();
        }

        super.onDestroy();
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.goalsRoot),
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
