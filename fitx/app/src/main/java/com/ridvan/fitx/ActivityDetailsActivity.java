
package com.ridvan.fitx;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.EdgeToEdge;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class ActivityDetailsActivity extends AppCompatActivity {

    private static final int ACTIVITY_PERMISSION_REQUEST = 220;

    private ActivityStepTracker stepTracker;

    private WeeklyActivityChartView weeklyGraph;

    private TextView stepsTab;
    private TextView caloriesTab;

    private TextView weeklyTotalLabel;
    private TextView weeklyTotal;
    private TextView weeklyDistance;

    private TextView statusText;
    private TextView permissionMessage;
    private TextView enableTrackingButton;

    private View distanceContainer;
    private View permissionPanel;

    private boolean showingCalories = false;

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_activity_details);

        stepTracker = new ActivityStepTracker(this);

        weeklyGraph =
                findViewById(R.id.activityWeeklyGraph);

        stepsTab =
                findViewById(R.id.activityStepsTab);

        caloriesTab =
                findViewById(R.id.activityCaloriesTab);

        weeklyTotalLabel =
                findViewById(R.id.activityWeeklyTotalLabel);

        weeklyTotal =
                findViewById(R.id.activityWeeklyTotal);

        weeklyDistance =
                findViewById(R.id.activityWeeklyDistance);

        distanceContainer =
                findViewById(R.id.activityDistanceContainer);

        statusText =
                findViewById(R.id.activityDetailsStatus);

        permissionPanel =
                findViewById(R.id.activityPermissionPanel);

        permissionMessage =
                findViewById(R.id.activityPermissionMessage);

        enableTrackingButton =
                findViewById(R.id.activityEnableTracking);

        findViewById(R.id.activityDetailsBack)
                .setOnClickListener(view -> finish());

        stepsTab.setOnClickListener(view -> {

            showingCalories = false;

            refreshScreen();
        });

        caloriesTab.setOnClickListener(view -> {

            showingCalories = true;

            refreshScreen();
        });

        enableTrackingButton.setOnClickListener(
                view -> requestActivityPermission()
        );

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.activityDetailsRoot),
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

        refreshScreen();
    }

    // =====================================
    // LIFECYCLE
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        stepTracker.start(this::refreshScreen);

        refreshScreen();
    }

    @Override
    protected void onPause() {

        stepTracker.stop();

        super.onPause();
    }

    // =====================================
    // REFRESH SCREEN
    // =====================================

    private void refreshScreen() {

        updatePermissionPanel();

        updateTabs();

        updateWeeklyGraph();

        updateStatus();
    }

    // =====================================
    // WEEKLY GRAPH
    // =====================================

    private void updateWeeklyGraph() {

        if (showingCalories) {

            updateWeeklyCalories();

            distanceContainer.setVisibility(View.GONE);

        } else {

            weeklyGraph.setData(
                    stepTracker.getWeeklySteps()
            );

            weeklyTotalLabel.setText(
                    "Total Steps This Week"
            );

            weeklyTotal.setText(
                    NumberFormat.getIntegerInstance()
                            .format(
                                    stepTracker.getWeeklyTotalSteps()
                            )
            );

            weeklyDistance.setText(
                    String.format(
                            Locale.US,
                            "%.2f km",
                            stepTracker.getWeeklyDistanceKm()
                    )
            );

            distanceContainer.setVisibility(View.VISIBLE);
        }
    }

    // =====================================
    // CENTRALIZED WEEKLY CALORIES
    // =====================================

    private void updateWeeklyCalories() {

        int[] weeklyCalories = new int[7];

        double weeklyCalorieTotal = 0.0;

        boolean hasRecordedData = false;

        Calendar calendar = Calendar.getInstance();

        int dayOfWeek =
                calendar.get(Calendar.DAY_OF_WEEK);

        int daysSinceMonday =
                (dayOfWeek + 5) % 7;

        calendar.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        SimpleDateFormat dateFormat =
                new SimpleDateFormat(
                        "yyyy-MM-dd",
                        Locale.US
                );

        // Monday to Sunday.

        for (int i = 0; i < 7; i++) {

            String date =
                    dateFormat.format(calendar.getTime());

            ActivityCaloriesManager.DailyCalories calories =
                    ActivityCaloriesManager.getCaloriesForDay(
                            this,
                            stepTracker,
                            date
                    );

            weeklyCalories[i] =
                    calories.getRoundedTotalCalories();

            weeklyCalorieTotal +=
                    calories.getTotalCalories();

            boolean hasSteps =
                    stepTracker.hasSampleForDay(date);

            boolean hasWorkout =
                    WorkoutMetrics.hasWorkoutDataForDay(
                            this,
                            date
                    );

            if (hasSteps || hasWorkout) {

                hasRecordedData = true;
            }

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        weeklyGraph.setData(weeklyCalories);

        weeklyTotalLabel.setText(
                "Estimated Active Calories This Week"
        );

        if (hasRecordedData) {

            weeklyTotal.setText(
                    NumberFormat.getIntegerInstance()
                            .format(
                                    Math.round(
                                            weeklyCalorieTotal
                                    )
                            ) + " kcal"
            );

        } else {

            weeklyTotal.setText("—");
        }
    }

    // =====================================
    // TAB APPEARANCE
    // =====================================

    private void updateTabs() {

        styleTab(
                stepsTab,
                !showingCalories
        );

        styleTab(
                caloriesTab,
                showingCalories
        );
    }

    private void styleTab(
            TextView tab,
            boolean selected) {

        int green =
                ContextCompat.getColor(
                        this,
                        R.color.fitx_green
                );

        int textPrimary =
                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_primary
                );

        int background =
                selected
                        ? green
                        : Color.rgb(48, 60, 53);

        GradientDrawable drawable =
                new GradientDrawable();

        drawable.setColor(background);

        drawable.setCornerRadius(
                getResources()
                        .getDisplayMetrics()
                        .density * 12
        );

        tab.setBackground(drawable);

        tab.setTextColor(
                selected
                        ? ContextCompat.getColor(
                        this,
                        R.color.fitx_background
                )
                        : textPrimary
        );

        tab.setSelected(selected);
    }

    // =====================================
    // SENSOR AND PERMISSION STATE
    // =====================================

    private void updatePermissionPanel() {

        if (!stepTracker.hasSensor()) {

            permissionPanel.setVisibility(View.VISIBLE);

            permissionMessage.setText(
                    "This device does not have a supported " +
                            "step-counter sensor. Camera workout " +
                            "calories can still be recorded."
            );

            enableTrackingButton.setVisibility(View.GONE);

        } else if (!stepTracker.hasPermission()) {

            permissionPanel.setVisibility(View.VISIBLE);

            permissionMessage.setText(
                    "FitX needs Physical Activity permission " +
                            "to record walking activity. Existing " +
                            "activity history remains stored locally."
            );

            enableTrackingButton.setVisibility(View.VISIBLE);

        } else {

            permissionPanel.setVisibility(View.GONE);
        }
    }

    // =====================================
    // ACTIVITY STATUS
    // =====================================

    private void updateStatus() {

        if (showingCalories) {

            updateCalorieStatus();

            return;
        }

        if (!stepTracker.hasSensor()) {

            statusText.setText(
                    "Step tracking is unavailable on this device."
            );

        } else if (!stepTracker.hasPermission()) {

            statusText.setText(
                    "Step tracking is disabled until you allow " +
                            "Physical Activity permission."
            );

        } else if (!stepTracker.hasTodaySample()) {

            statusText.setText(
                    "Waiting for the first step-counter reading. " +
                            "Move with your phone to begin tracking."
            );

        } else {

            statusText.setText(
                    "Showing recorded step observations. " +
                            "History may be incomplete when FitX " +
                            "was not actively tracking."
            );
        }
    }

    // =====================================
    // CALORIE ESTIMATION STATUS
    // =====================================

    private void updateCalorieStatus() {

        String message =
                "Estimated active calories from walking, " +
                        "Daily Quest and Freestyle. " +
                        "Based on a 60 kg reference weight.";

        long excludedSteps =
                stepTracker.getWeeklyExcludedSteps();

        if (excludedSteps > 0L) {

            message += " Ambiguous step intervals are excluded " +
                    "from new walking calorie estimates.";
        }

        if (!stepTracker.hasSensor() ||
                !stepTracker.hasPermission()) {

            message += " Walking data may be unavailable " +
                    "or incomplete.";
        }

        message += " Historical estimates may include overlap.";

        statusText.setText(message);
    }

    // =====================================
    // REQUEST PERMISSION
    // =====================================

    private void requestActivityPermission() {

        if (!stepTracker.hasSensor()) {
            return;
        }

        if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.Q &&
                !stepTracker.hasPermission()) {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{
                            Manifest.permission.ACTIVITY_RECOGNITION
                    },
                    ACTIVITY_PERMISSION_REQUEST
            );

        } else {

            stepTracker.start(this::refreshScreen);

            refreshScreen();
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == ACTIVITY_PERMISSION_REQUEST) {

            if (grantResults.length > 0 &&
                    grantResults[0] ==
                            PackageManager.PERMISSION_GRANTED) {

                stepTracker.start(this::refreshScreen);
            }

            refreshScreen();
        }
    }
}
