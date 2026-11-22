
package com.ridvan.fitx;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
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

        selectedStart =
                DailyGoalsPreferences.getStartTime(this);

        selectedEnd =
                DailyGoalsPreferences.getEndTime(this);

        // Load saved reminder preference.

        remindersCheckBox.setChecked(
                DailyGoalsPreferences.areRemindersEnabled(this)
        );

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

        updateTimeDisplay();
        updateNotificationStatus();
        setupWindowInsets();
    }

    // =====================================
    // FITX DESIGN 3 TIME PICKER
    // =====================================

    private void openTimePicker(boolean isStart) {

        int selected = isStart
                ? selectedStart
                : selectedEnd;

        int hour = selected / 60;
        int minute = selected % 60;

        // Use our custom dark charcoal and
        // mint-green FitX clock theme.

        TimePickerDialog dialog =
                new TimePickerDialog(
                        this,

                        // Custom theme from styles.xml
                        R.style.FitXTimePickerTheme,

                        (picker, pickedHour, pickedMinute) -> {

                            int newTime =
                                    pickedHour * 60
                                            + pickedMinute;

                            if (isStart) {

                                selectedStart = newTime;

                            } else {

                                selectedEnd = newTime;
                            }

                            // Validate selected time.
                            updateTimeDisplay();
                        },

                        hour,
                        minute,
                        false
                );

        dialog.show();
    }

    // =====================================
    // UPDATE SELECTED TIMES
    // =====================================

    private void updateTimeDisplay() {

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

        // Validate the maximum 5-hour window.

        boolean valid =
                DailyGoalsPreferences.isValidWindow(
                        selectedStart,
                        selectedEnd
                );

        saveGoalsButton.setEnabled(valid);
        saveGoalsButton.setAlpha(valid ? 1f : 0.5f);

        if (valid) {

            int duration =
                    selectedEnd - selectedStart;

            windowSummary.setText(
                    "Workout window: "
                            + DailyGoalsPreferences
                            .formatDuration(duration)
            );

            windowError.setVisibility(View.GONE);

        } else {

            windowSummary.setText(
                    "Invalid workout window"
            );

            windowError.setText(
                    "End time must be later than start time "
                            + "and no more than 5 hours after it."
            );

            windowError.setVisibility(View.VISIBLE);
        }
    }

    // =====================================
    // SAVE DAILY GOALS
    // =====================================

    private void saveDailyGoals() {

        boolean saved =
                DailyGoalsPreferences.saveWorkoutWindow(
                        this,
                        selectedStart,
                        selectedEnd
                );

        if (!saved) {

            Toast.makeText(
                    this,
                    "Please select a valid workout window",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Save reminder preference.

        DailyGoalsPreferences.setRemindersEnabled(
                this,
                remindersCheckBox.isChecked()
        );

        // Update scheduled workout reminders.

        DailyReminderScheduler.refresh(this);

        Toast.makeText(
                this,
                "Daily Goals saved",
                Toast.LENGTH_SHORT
        ).show();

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
