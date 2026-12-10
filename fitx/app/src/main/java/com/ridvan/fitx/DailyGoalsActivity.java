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

    // =====================================
    // ACCOUNT AND SCHEDULE SECURITY
    // =====================================

    private String activityUserUid;

    private boolean lastEditAllowed;
    private boolean maintenanceMode;

    private TimeSecurityManager.Status timeStatus;

    private int lastDisplayedStart = -1;
    private int lastDisplayedEnd = -1;

    private final Handler uiHandler =
            new Handler(Looper.getMainLooper());

    private final Runnable restrictionTicker =
            new Runnable() {

                @Override
                public void run() {

                    if (isFinishing() || isDestroyed()) {

                        return;
                    }

                    if (!isCurrentActivityUser()) {

                        finish();

                        return;
                    }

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

        if (!UserStorage.hasAuthenticatedUser()) {

            finish();

            return;
        }

        activityUserUid =
                UserStorage.getCurrentUserId();

        if (!isCurrentActivityUser()) {

            finish();

            return;
        }

        timeStatus =
                TimeSecurityManager.validateTime(this);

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
                canEditSchedule();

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
    // ACCOUNT OWNERSHIP
    // =====================================

    private boolean isCurrentActivityUser() {

        return activityUserUid != null

                && AccountDeletionState.isAccountActive(

                this,

                activityUserUid
        );
    }

    // =====================================
    // DEVICE TIME VALIDATION
    // =====================================

    private boolean hasValidDeviceTime() {

        if (!isCurrentActivityUser()) {

            return false;
        }

        timeStatus =
                TimeSecurityManager.validateTime(this);

        return timeStatus ==
                TimeSecurityManager.Status.VALID;
    }

    // =====================================
    // SCHEDULE EDITING VALIDATION
    // =====================================

    private boolean canEditSchedule() {

        return hasValidDeviceTime()

                && !DailyGoalsPreferences
                .isMaintenanceMode(this)

                && DailyGoalsPreferences
                .canEditWorkoutWindow(this);
    }

    // =====================================
    // LOAD SAVED OR PENDING SCHEDULE
    // =====================================

    private void loadSavedWorkoutWindow() {

        if (!isCurrentActivityUser()) {

            return;
        }

        if (DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            // Display a pending schedule if one
            // exists. Otherwise display the
            // currently active workout window.

            selectedStart =
                    DailyGoalsPreferences
                            .getDisplayedStartTime(this);

            selectedEnd =
                    DailyGoalsPreferences
                            .getDisplayedEndTime(this);

        } else {

            selectedStart = -1;

            selectedEnd = -1;
        }

        lastDisplayedStart = selectedStart;

        lastDisplayedEnd = selectedEnd;
    }

    // =====================================
    // REFRESH SCHEDULE RESTRICTIONS
    // =====================================

    private void refreshScheduleRestriction() {

        if (!isCurrentActivityUser()) {

            finish();

            return;
        }

        TimeSecurityManager.Status previousStatus =
                timeStatus;

        boolean validTime =
                hasValidDeviceTime();

        if (!validTime) {

            lastEditAllowed = false;

            dismissTimePicker();

            updateTimeDisplay();

            return;
        }

        // Evaluate the active plan only after
        // successful time validation.

        WorkoutPlanManager.getDailyPlan(this);

        boolean newMaintenance =
                DailyGoalsPreferences
                        .isMaintenanceMode(this);

        boolean canEdit =
                canEditSchedule();

        boolean statusChanged =
                previousStatus != timeStatus;

        int displayedStart =
                DailyGoalsPreferences
                        .hasConfiguredWorkoutWindow(this)

                        ? DailyGoalsPreferences
                          .getDisplayedStartTime(this)

                        : -1;

        int displayedEnd =
                DailyGoalsPreferences
                        .hasConfiguredWorkoutWindow(this)

                        ? DailyGoalsPreferences
                          .getDisplayedEndTime(this)

                        : -1;

        boolean scheduleChanged =

                displayedStart != lastDisplayedStart

                        || displayedEnd != lastDisplayedEnd;

        if (canEdit != lastEditAllowed

                || newMaintenance != maintenanceMode

                || statusChanged

                || scheduleChanged) {

            lastEditAllowed = canEdit;

            maintenanceMode = newMaintenance;

            if (!canEdit

                    || scheduleChanged

                    || statusChanged) {

                loadSavedWorkoutWindow();

                dismissTimePicker();
            }

            updateTimeDisplay();
        }
    }

    // =====================================
    // DISMISS TIME PICKER
    // =====================================

    private void dismissTimePicker() {

        if (activeTimePicker != null

                && activeTimePicker.isShowing()) {

            activeTimePicker.dismiss();
        }
    }

    // =====================================
    // TIME PICKER
    // =====================================

    private void openTimePicker(boolean isStart) {

        if (!canEditSchedule()) {

            showScheduleLockedMessage();

            updateTimeDisplay();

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

                        now.get(
                                java.util.Calendar.HOUR_OF_DAY
                        ) * 60

                                + now.get(
                                java.util.Calendar.MINUTE
                        ),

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

                    // Revalidate before accepting
                    // a new selected time.

                    if (!canEditSchedule()) {

                        loadSavedWorkoutWindow();

                        showScheduleLockedMessage();

                        updateTimeDisplay();

                        return;
                    }

                    int time =
                            hour * 60 + minute;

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

                                selectedEnd
                        )) {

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

    // =====================================
    // SCHEDULE RESTRICTION MESSAGE
    // =====================================

    private void showScheduleLockedMessage() {

        String message;

        if (!hasValidDeviceTime()) {

            message =
                    TimeSecurityManager
                            .getStatusMessage(timeStatus);

        } else {

            message =
                    DailyGoalsPreferences
                            .getWorkoutWindowEditHint(this);
        }

        Toast.makeText(

                this,

                message,

                Toast.LENGTH_LONG

        ).show();
    }

    // =====================================
    // FORMAT WORKOUT WINDOW
    // =====================================

    private String formatWindow(
            int start,
            int end) {

        if (start < 0 || end < 0) {

            return "Not configured";
        }

        return DailyGoalsPreferences.formatTime(start)

                + " – "

                + DailyGoalsPreferences.formatTime(end);
    }

    // =====================================
    // CHECK FOR UNSAVED SCHEDULE CHANGES
    // =====================================

    private boolean hasUnsavedScheduleChanges() {

        if (!DailyGoalsPreferences
                .hasConfiguredWorkoutWindow(this)) {

            return selectedStart >= 0

                    && selectedEnd >= 0;
        }

        return selectedStart !=

                DailyGoalsPreferences
                        .getDisplayedStartTime(this)

                || selectedEnd !=

                DailyGoalsPreferences
                        .getDisplayedEndTime(this);
    }

    // =====================================
    // INVALID DEVICE TIME DISPLAY
    // =====================================

    private void showTimeRestriction() {

        startTimeButton.setEnabled(false);

        endTimeButton.setEnabled(false);

        startTimeButton.setAlpha(0.5f);

        endTimeButton.setAlpha(0.5f);

        // Prevent time-dependent settings from
        // being saved while validation fails.

        remindersCheckBox.setEnabled(false);

        saveGoalsButton.setEnabled(false);

        saveGoalsButton.setAlpha(0.5f);

        saveGoalsButton.setText(
                "Device Time Restricted"
        );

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

        windowSummary.setText(
                "Schedule changes temporarily restricted"
        );

        windowError.setText(

                TimeSecurityManager
                        .getStatusMessage(timeStatus)
        );

        windowError.setTextColor(0xFFFF6B6B);

        reminderDescription.setText(

                "Workout reminders are temporarily paused "
                        + "until your device time is valid."
        );

        rewardDescription.setText(

                "Your existing workout progress and rewards "
                        + "are preserved. Restore the correct "
                        + "device date and time to continue."
        );
    }

    // =====================================
    // DISPLAY SETTINGS
    // =====================================

    private void updateTimeDisplay() {

        if (!isCurrentActivityUser()) {

            finish();

            return;
        }

        boolean validTime =
                hasValidDeviceTime();

        if (!validTime) {

            showTimeRestriction();

            return;
        }

        maintenanceMode =
                DailyGoalsPreferences
                        .isMaintenanceMode(this);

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

        remindersCheckBox.setEnabled(true);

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

                    "Complete all daily targets: "
                            + "+25 XP and 1 trophy."

                            + "\n\nPartial workouts save your "
                            + "progress but do not award XP "
                            + "or trophies."

                            + "\n\nDaily progress resets "
                            + "at midnight."
            );

            saveGoalsButton.setText(
                    "Save Reminder Settings"
            );

            saveGoalsButton.setEnabled(
                    reminderChanged
            );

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
                canEditSchedule();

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

                endTimeButton.isEnabled()

                        ? 1f

                        : 0.5f
        );

        // =====================================
        // VALIDATE SELECTED WORKOUT WINDOW
        // =====================================

        boolean valid =
                DailyGoalsPreferences.isValidWindow(

                        selectedStart,

                        selectedEnd
                );

        boolean scheduleChanged =
                hasUnsavedScheduleChanges();

        boolean canSave;

        if (!configured) {

            canSave = canEdit && valid;

        } else if (canEdit && scheduleChanged) {

            canSave = valid;

        } else {

            canSave = reminderChanged;
        }

        saveGoalsButton.setEnabled(canSave);

        saveGoalsButton.setAlpha(

                canSave ? 1f : 0.5f
        );

        if (!configured) {

            saveGoalsButton.setText(
                    "Save Workout Schedule"
            );

        } else if (canEdit && scheduleChanged) {

            saveGoalsButton.setText(
                    "Save Changes"
            );

        } else {

            saveGoalsButton.setText(
                    "Save Reminder Settings"
            );
        }

        // =====================================
        // ACTIVE AND PENDING SCHEDULE DISPLAY
        // =====================================

        boolean pending = configured

                && (

                DailyGoalsPreferences
                        .getDisplayedStartTime(this)

                        != DailyGoalsPreferences
                        .getStartTime(this)

                        ||

                        DailyGoalsPreferences
                                .getDisplayedEndTime(this)

                                != DailyGoalsPreferences
                                .getEndTime(this)
        );

        StringBuilder summary =
                new StringBuilder();

        if (configured) {

            summary.append("Active schedule: ")

                    .append(

                            formatWindow(

                                    DailyGoalsPreferences
                                            .getStartTime(this),

                                    DailyGoalsPreferences
                                            .getEndTime(this)
                            )
                    );
        }

        if (pending) {

            if (summary.length() > 0) {

                summary.append("\n\n");
            }

            summary.append("Pending schedule: ")

                    .append(

                            formatWindow(

                                    DailyGoalsPreferences
                                            .getDisplayedStartTime(this),

                                    DailyGoalsPreferences
                                            .getDisplayedEndTime(this)
                            )
                    );
        }

        if (valid) {

            if (summary.length() > 0) {

                summary.append("\n\n");
            }

            if (scheduleChanged && configured) {

                summary.append("Selected schedule: ")

                        .append(

                                formatWindow(

                                        selectedStart,

                                        selectedEnd
                                )
                        )

                        .append("\n");
            }

            summary.append("Workout window: ")

                    .append(

                            DailyGoalsPreferences
                                    .formatDuration(

                                            selectedEnd
                                                    - selectedStart
                                    )
                    );

        } else {

            if (summary.length() > 0) {

                summary.append("\n\n");
            }

            if (selectedStart < 0
                    || selectedEnd < 0) {

                summary.append(

                        "Select your preferred workout times"
                );

            } else {

                summary.append(
                        "Invalid workout window"
                );
            }
        }

        windowSummary.setText(
                summary.toString()
        );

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

        } else if (selectedStart < 0
                || selectedEnd < 0) {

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

        } else if (scheduleChanged) {

            windowError.setText(

                    "Schedule unlocked. Your changes "
                            + "will apply to the next eligible "
                            + "Daily Quest cycle."
            );

            windowError.setTextColor(

                    ContextCompat.getColor(

                            this,

                            R.color.fitx_green
                    )
            );

        } else {

            windowError.setText(

                    DailyGoalsPreferences
                            .getWorkoutWindowEditHint(this)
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

                        + "\n\n• 1 hour before your window ends "

                        + "(for windows longer than 1 hour)"

                        + "\n\nPending schedule changes will "
                        + "use the new reminder timings when "
                        + "they become active."
        );

        // =====================================
        // SESSION-BASED REWARD INFORMATION
        // =====================================

        rewardDescription.setText(

                "Start within your workout window: "
                        + "+25 XP and 1 trophy."

                        + "\n\nStart outside your workout window: "
                        + "+20 XP and 0.5 trophy."

                        + "\n\nYour reward is determined by "
                        + "your workout start time, provided "
                        + "you finish within the same quest cycle."

                        + "\n\nDaily Quests reset at your "
                        + "scheduled workout start time, "
                        + "not at midnight."

                        + "\n\nCompleting your quest outside "
                        + "the preferred window still "
                        + "maintains your streak."
        );
    }

    // =====================================
    // SAVE SETTINGS
    // =====================================

    private void saveDailyGoals() {

        if (!isCurrentActivityUser()) {

            finish();

            return;
        }

        if (!hasValidDeviceTime()) {

            showScheduleLockedMessage();

            updateTimeDisplay();

            return;
        }

        maintenanceMode =
                DailyGoalsPreferences
                        .isMaintenanceMode(this);

        boolean canEdit =
                canEditSchedule();

        boolean configured =
                DailyGoalsPreferences
                        .hasConfiguredWorkoutWindow(this);

        boolean scheduleChanged =
                hasUnsavedScheduleChanges();

        // =====================================
        // REGULAR WORKOUT SCHEDULE
        // =====================================

        if (!maintenanceMode

                && (!configured || scheduleChanged)) {

            if (!canEdit) {

                loadSavedWorkoutWindow();

                showScheduleLockedMessage();

                updateTimeDisplay();

                return;
            }

            if (!DailyGoalsPreferences.isValidWindow(

                    selectedStart,

                    selectedEnd
            )) {

                Toast.makeText(

                        this,

                        "Select a valid workout window.",

                        Toast.LENGTH_SHORT

                ).show();

                return;
            }

            // Revalidate immediately before
            // saving the schedule.

            if (!hasValidDeviceTime()

                    || !isCurrentActivityUser()) {

                showScheduleLockedMessage();

                updateTimeDisplay();

                return;
            }

            // First-time schedules apply immediately.
            // Existing schedules are staged for the
            // next eligible quest cycle.

            if (!DailyGoalsPreferences.saveWorkoutWindow(

                    this,

                    selectedStart,

                    selectedEnd
            )) {

                Toast.makeText(

                        this,

                        "Unable to save workout window",

                        Toast.LENGTH_SHORT

                ).show();

                updateTimeDisplay();

                return;
            }
        }

        // =====================================
        // SAVE REMINDER PREFERENCES
        // =====================================

        if (!isCurrentActivityUser()) {

            finish();

            return;
        }

        if (!hasValidDeviceTime()) {

            updateTimeDisplay();

            return;
        }

        DailyGoalsPreferences.setRemindersEnabled(

                this,

                remindersCheckBox.isChecked()
        );

        DailyReminderScheduler.refresh(this);

        String message;

        if (maintenanceMode || !scheduleChanged) {

            message = "Reminder settings saved";

        } else if (!configured) {

            message = "Workout schedule saved";

        } else {

            message =

                    "Schedule saved. Changes apply "
                            + "to your next eligible quest.";
        }

        Toast.makeText(

                this,

                message,

                Toast.LENGTH_LONG

        ).show();

        loadSavedWorkoutWindow();

        updateTimeDisplay();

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

                    "Notification permission is managed "
                            + "by Android."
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

                            && grantResults[0] ==

                            PackageManager.PERMISSION_GRANTED;

            if (!granted) {

                Toast.makeText(

                        this,

                        "Enable FitX notifications "
                                + "in Android Settings.",

                        Toast.LENGTH_LONG

                ).show();

            } else if (isCurrentActivityUser()

                    && hasValidDeviceTime()) {

                DailyReminderScheduler.refresh(this);
            }

            updateNotificationStatus();
        }
    }

    // =====================================
    // RESUME SETTINGS
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        if (isFinishing()

                || isDestroyed()

                || startTimeButton == null) {

            return;
        }

        if (!isCurrentActivityUser()) {

            finish();

            return;
        }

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
    // PAUSE SETTINGS
    // =====================================

    @Override
    protected void onPause() {

        uiHandler.removeCallbacks(
                restrictionTicker
        );

        super.onPause();
    }

    // =====================================
    // CLEAN UP ACTIVITY
    // =====================================

    @Override
    protected void onDestroy() {

        uiHandler.removeCallbacksAndMessages(
                null
        );

        dismissTimePicker();

        super.onDestroy();
    }

    // =====================================
    // SYSTEM WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(

                findViewById(R.id.goalsRoot),

                (view, insets) -> {

                    Insets bars =
                            insets.getInsets(

                                    WindowInsetsCompat.Type
                                            .systemBars()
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