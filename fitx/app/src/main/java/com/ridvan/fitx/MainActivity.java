package com.ridvan.fitx;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.util.Calendar;

public class MainActivity extends AppCompatActivity {

    // =====================================
    // HOME AND SETTINGS
    // =====================================

    private ScrollView homeScrollView;
    private View settingsPlaceholder;

    private RecyclerView dashboardRecyclerView;
    private DashboardAdapter dashboardAdapter;

    // =====================================
    // DAILY QUEST VIEWS
    // =====================================

    private View dailyQuestCard;
    private View startWorkoutButton;
    private View questLockedOverlay;

    private TextView questResetTimer;
    private TextView headerStreakCount;
    private TextView dailyWindowStatus;
    private TextView notificationUnreadDot;

    // =====================================
    // ACCOUNT AND TIME SECURITY
    // =====================================

    private String activityUserUid;

    private TimeSecurityManager.Status lastTimeStatus;

    private String lastQuestCycleKey = "";

    private boolean lastMaintenanceMode = false;

    // =====================================
    // BOTTOM NAVIGATION
    // =====================================

    private LinearLayout homeSelection;
    private LinearLayout settingsSelection;

    private ImageView homeIcon;
    private ImageView settingsIcon;

    private TextView homeText;
    private TextView settingsText;

    private static final int COLOR_SELECTED =
            Color.rgb(23, 23, 23);

    private static final int COLOR_UNSELECTED =
            Color.rgb(163, 163, 163);

    private static final int COLOR_GREEN =
            Color.rgb(83, 237, 141);

    private static final int COLOR_MUTED =
            Color.rgb(153, 153, 153);

    // =====================================
    // BACK NAVIGATION
    // =====================================

    private OnBackPressedCallback settingsBackCallback;

    // =====================================
    // LEADERBOARD ACTIVITY RESULT
    // =====================================

    private final ActivityResultLauncher<Intent>
            leaderboardLauncher = registerForActivityResult(

            new ActivityResultContracts.StartActivityForResult(),

            result -> {

                if (result.getResultCode() != RESULT_OK
                        || result.getData() == null) {

                    return;
                }

                String destination =
                        result.getData().getStringExtra(
                                LeaderboardActivity.EXTRA_DESTINATION
                        );

                if (LeaderboardActivity.DESTINATION_HOME
                        .equals(destination)) {

                    showHome();

                } else if (
                        LeaderboardActivity.DESTINATION_SETTINGS
                                .equals(destination)) {

                    showSettings();
                }
            }
    );

    // =====================================
    // COUNTDOWN AND NOTIFICATION REFRESH
    // =====================================

    private final Handler uiHandler =
            new Handler(Looper.getMainLooper());

    private final Runnable uiTicker = new Runnable() {

        @Override
        public void run() {

            if (isFinishing() || isDestroyed()) {

                return;
            }

            if (!validateActivityAccount()) {

                return;
            }

            refreshSecureHome();

            refreshNotificationBadge();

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

        AppCompatDelegate.setDefaultNightMode(
                AppCompatDelegate.MODE_NIGHT_YES
        );

        super.onCreate(savedInstanceState);

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            openAuthentication();

            return;
        }

        activityUserUid = user.getUid();

        // BLOCK DASHBOARD DURING ACCOUNT DELETION

        if (AccountDeletionState.isDeleting(
                this,
                activityUserUid
        )) {

            openDeletionRecovery();

            return;
        }

        // FIRST-LAUNCH ONBOARDING

        if (!OnboardingPreferences.isCompleted(this)) {

            Intent intent = new Intent(
                    this,
                    OnboardingActivity.class
            );

            startActivity(intent);

            finish();

            return;
        }

        // Establish the persistent device time
        // reference before loading quest state.

        TimeSecurityManager.validateTime(this);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_main);

        dailyWindowStatus =
                findViewById(R.id.dailyWindowStatus);

        homeScrollView =
                findViewById(R.id.homeScrollView);

        settingsPlaceholder =
                findViewById(R.id.settingsPlaceholder);

        setupNavigation();

        setupBackNavigation();

        setupProfile();

        setupSettingsRows();

        setupDashboard();

        setupDailyQuest();

        updateLevelUI();

        refreshHomeUsername();

        refreshNotificationBadge();

        refreshSecureHome();

        setupWindowInsets();

        // Restore Settings after activity recreation.

        if (savedInstanceState != null

                && savedInstanceState.getBoolean(
                "fitx_settings_visible",
                false
        )) {

            showSettings();
        }
    }

    // =====================================
    // VALIDATE ACTIVITY ACCOUNT
    // =====================================

    private boolean validateActivityAccount() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null

                || !user.isEmailVerified()

                || activityUserUid == null

                || !activityUserUid.equals(
                user.getUid()
        )) {

            openAuthentication();

            return false;
        }

        if (AccountDeletionState.isDeleting(
                this,
                activityUserUid
        )) {

            openDeletionRecovery();

            return false;
        }

        return AccountDeletionState.isAccountActive(
                this,
                activityUserUid
        );
    }

    // =====================================
    // OPEN AUTHENTICATION
    // =====================================

    private void openAuthentication() {

        uiHandler.removeCallbacks(uiTicker);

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
    }

    // =====================================
    // SAVE SCREEN STATE
    // =====================================

    @Override
    protected void onSaveInstanceState(
            Bundle outState) {

        outState.putBoolean(

                "fitx_settings_visible",

                settingsPlaceholder != null

                        && settingsPlaceholder.getVisibility()
                        == View.VISIBLE
        );

        super.onSaveInstanceState(outState);
    }

    // =====================================
    // BACK NAVIGATION
    // =====================================

    private void setupBackNavigation() {

        settingsBackCallback =
                new OnBackPressedCallback(false) {

                    @Override
                    public void handleOnBackPressed() {

                        showHome();
                    }
                };

        getOnBackPressedDispatcher().addCallback(
                this,
                settingsBackCallback
        );
    }

    // =====================================
    // THREE-ITEM BOTTOM NAVIGATION
    // =====================================

    private void setupNavigation() {

        homeSelection =
                findViewById(R.id.homeSelection);

        settingsSelection =
                findViewById(R.id.settingsSelection);

        homeIcon =
                findViewById(R.id.homeIcon);

        settingsIcon =
                findViewById(R.id.settingsIcon);

        homeText =
                findViewById(R.id.homeText);

        settingsText =
                findViewById(R.id.settingsText);

        LinearLayout navHome =
                findViewById(R.id.navHome);

        LinearLayout navSettings =
                findViewById(R.id.navSettings);

        LinearLayout navLeaderboard =
                findViewById(R.id.navLeaderboard);

        navHome.setOnClickListener(
                view -> showHome()
        );

        navSettings.setOnClickListener(
                view -> showSettings()
        );

        navLeaderboard.setOnClickListener(view -> {

            if (!validateActivityAccount()) {

                return;
            }

            Intent intent = new Intent(
                    MainActivity.this,
                    LeaderboardActivity.class
            );

            leaderboardLauncher.launch(intent);

            if (android.os.Build.VERSION.SDK_INT < 34) {

                overridePendingTransition(0, 0);
            }
        });

        updateNavigationSelection(true);
    }

    // =====================================
    // SHOW HOME
    // =====================================

    private void showHome() {

        if (!validateActivityAccount()) {

            return;
        }

        homeScrollView.setVisibility(View.VISIBLE);

        settingsPlaceholder.setVisibility(View.GONE);

        settingsBackCallback.setEnabled(false);

        updateNavigationSelection(true);

        refreshHomeUsername();

        refreshSecureHome();

        refreshNotificationBadge();

        updateLevelUI();

        if (dashboardAdapter != null) {

            dashboardAdapter.notifyDataSetChanged();
        }
    }

    // =====================================
    // SHOW SETTINGS
    // =====================================

    private void showSettings() {

        if (!validateActivityAccount()) {

            return;
        }

        refreshSettingsProfilePhoto();

        homeScrollView.setVisibility(View.GONE);

        settingsPlaceholder.setVisibility(View.VISIBLE);

        settingsBackCallback.setEnabled(true);

        updateNavigationSelection(false);
    }

    // =====================================
    // NAVIGATION COLORS
    // =====================================

    private void updateNavigationSelection(
            boolean homeSelected) {

        if (homeSelected) {

            homeSelection.setBackgroundResource(
                    R.drawable.bg_nav_selected
            );

            settingsSelection.setBackground(null);

            homeIcon.setColorFilter(COLOR_SELECTED);

            homeText.setTextColor(COLOR_SELECTED);

            settingsIcon.setColorFilter(COLOR_UNSELECTED);

            settingsText.setTextColor(COLOR_UNSELECTED);

        } else {

            settingsSelection.setBackgroundResource(
                    R.drawable.bg_nav_selected
            );

            homeSelection.setBackground(null);

            settingsIcon.setColorFilter(COLOR_SELECTED);

            settingsText.setTextColor(COLOR_SELECTED);

            homeIcon.setColorFilter(COLOR_UNSELECTED);

            homeText.setTextColor(COLOR_UNSELECTED);
        }
    }

    // =====================================
    // HOME PROFILE AND NOTIFICATIONS
    // =====================================

    private void setupProfile() {

        View profileCard =
                findViewById(R.id.profileCard);

        View notificationBellButton =
                findViewById(R.id.notificationBellButton);

        notificationUnreadDot =
                findViewById(R.id.notificationUnreadDot);

        headerStreakCount =
                findViewById(R.id.headerStreakCount);

        profileCard.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    ProfileActivity.class
            );

            startActivity(intent);
        });

        notificationBellButton.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    NotificationCenterActivity.class
            );

            startActivity(intent);
        });

        refreshNotificationBadge();
    }

    // =====================================
    // SETTINGS MENU
    // =====================================

    private void setupSettingsRows() {

        View profileRow =
                findViewById(R.id.settingsProfileRow);

        View workoutRow =
                findViewById(R.id.settingsWorkoutRow);

        View goalsRow =
                findViewById(R.id.settingsGoalsRow);

        View privacyRow =
                findViewById(R.id.settingsPrivacyRow);

        View aboutRow =
                findViewById(R.id.settingsAboutRow);

        // PROFILE

        profileRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    ProfileActivity.class
            );

            startActivity(intent);
        });

        // WORKOUT PREFERENCES

        workoutRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    WorkoutPreferencesActivity.class
            );

            startActivity(intent);
        });

        // DAILY GOALS AND REMINDERS

        goalsRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    DailyGoalsActivity.class
            );

            startActivity(intent);
        });

        // PRIVACY AND DATA

        privacyRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    PrivacyDataActivity.class
            );

            startActivity(intent);
        });

        // ABOUT FITX

        aboutRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    AboutFitXActivity.class
            );

            startActivity(intent);
        });
    }

    // =====================================
    // TEMPORARY SETTINGS DESTINATION
    // =====================================

    private void showPendingSettingsPage(
            String pageName) {

        Toast.makeText(

                this,

                pageName + " page coming soon",

                Toast.LENGTH_SHORT

        ).show();
    }

    // =====================================
    // REFRESH ACCOUNT-SPECIFIC USERNAME
    // =====================================

    private void refreshHomeUsername() {

        SharedPreferences preferences =
                UserStorage.getPreferencesForUser(

                        this,

                        "fitx_profile",

                        activityUserUid
                );

        String username =
                preferences.getString(
                        "username",
                        "Athlete"
                );

        if (username == null
                || username.trim().isEmpty()) {

            username = "Athlete";
        }

        TextView greeting =
                findViewById(R.id.profileGreeting);

        greeting.setText(
                "Hey, " + username + "!"
        );
    }

    // =====================================
    // DASHBOARD CAROUSEL
    // =====================================

    private void setupDashboard() {

        dashboardRecyclerView =
                findViewById(R.id.dashboardRecyclerView);

        LinearLayoutManager layoutManager =
                new LinearLayoutManager(

                        this,

                        LinearLayoutManager.HORIZONTAL,

                        false
                );

        dashboardRecyclerView.setLayoutManager(
                layoutManager
        );

        dashboardRecyclerView.setHasFixedSize(true);

        dashboardRecyclerView.setNestedScrollingEnabled(
                false
        );

        dashboardRecyclerView.setOverScrollMode(
                View.OVER_SCROLL_NEVER
        );

        dashboardAdapter =
                new DashboardAdapter(this);

        dashboardRecyclerView.setAdapter(
                dashboardAdapter
        );
    }

    // =====================================
    // SECURE HOME REFRESH
    // =====================================

    private void refreshSecureHome() {

        if (!AccountDeletionState.isAccountActive(
                this,
                activityUserUid
        )) {

            return;
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        this
                );

        boolean statusChanged =
                status != lastTimeStatus;

        lastTimeStatus = status;

        // Do not evaluate or advance quest cycles
        // from the home refresh while time is invalid.

        if (status != TimeSecurityManager.Status.VALID) {

            showTimeSecurityRestriction(status);

            if (statusChanged) {

                DailyReminderScheduler.cancelScheduled(
                        this
                );
            }

            return;
        }

        try {

            refreshDailyQuest();

            refreshWeeklyStreak();

            refreshDailyWindowStatus();

            WorkoutPlanManager.DailyPlan plan =
                    WorkoutPlanManager.getDailyPlan(this);

            boolean cycleChanged =

                    !plan.dateKey.equals(lastQuestCycleKey)

                            || plan.maintenance
                            != lastMaintenanceMode;

            // Refresh reminders and dashboard cards
            // when a new cycle begins or time recovers.

            if (statusChanged || cycleChanged) {

                lastQuestCycleKey =
                        plan.dateKey;

                lastMaintenanceMode =
                        plan.maintenance;

                DailyReminderScheduler.refresh(this);

                updateLevelUI();

                if (dashboardAdapter != null) {

                    dashboardAdapter.notifyDataSetChanged();
                }

                FirebaseSyncManager
                        .requestSynchronization();
            }

        } catch (RuntimeException exception) {

            android.util.Log.e(

                    "FitXHome",

                    "Unable to refresh secure quest state",

                    exception
            );

            if (startWorkoutButton != null) {

                startWorkoutButton.setEnabled(false);

                startWorkoutButton.setClickable(false);

                ((TextView) startWorkoutButton)
                        .setText("Workout Unavailable");
            }
        }
    }

    // =====================================
    // DISPLAY TIME SECURITY RESTRICTION
    // =====================================

    private void showTimeSecurityRestriction(
            TimeSecurityManager.Status status) {

        if (dailyQuestCard == null) {

            return;
        }

        // Keep the Daily Quest unavailable.
        // Do not display a false reset countdown.

        if (startWorkoutButton != null) {

            startWorkoutButton.setEnabled(false);

            startWorkoutButton.setClickable(false);

            ((TextView) startWorkoutButton)
                    .setText("Device Time Restricted");
        }

        if (questLockedOverlay != null) {

            // The existing overlay represents a
            // completed quest, not a clock error.

            questLockedOverlay.setVisibility(
                    View.GONE
            );
        }

        if (questResetTimer != null) {

            questResetTimer.setText("—");
        }

        TextView questDescription =
                dailyQuestCard.findViewById(
                        R.id.questDescription
                );

        if (questDescription != null) {

            questDescription.setText(

                    TimeSecurityManager
                            .getStatusMessage(status)
            );
        }

        if (dailyWindowStatus != null) {

            dailyWindowStatus.setText(
                    "Rewards temporarily restricted"
            );
        }

        TextView questReward =
                dailyQuestCard.findViewById(
                        R.id.questXpReward
                );

        if (questReward != null) {

            questReward.setText("XP paused");
        }
    }

    // =====================================
    // DAILY QUEST INITIALIZATION
    // =====================================

    private void setupDailyQuest() {

        dailyQuestCard =
                findViewById(R.id.dailyQuestCard);

        startWorkoutButton =
                dailyQuestCard.findViewById(
                        R.id.startbutton
                );

        questLockedOverlay =
                dailyQuestCard.findViewById(
                        R.id.questLockedOverlay
                );

        questResetTimer =
                dailyQuestCard.findViewById(
                        R.id.questResetTimer
                );

        startWorkoutButton.setOnClickListener(view -> {

            if (!validateActivityAccount()) {

                return;
            }

            // Revalidate device time immediately
            // before opening the camera activity.

            TimeSecurityManager.Status status =
                    TimeSecurityManager.validateTime(
                            this
                    );

            if (status !=
                    TimeSecurityManager.Status.VALID) {

                showTimeSecurityRestriction(status);

                Toast.makeText(

                        this,

                        TimeSecurityManager
                                .getStatusMessage(status),

                        Toast.LENGTH_LONG

                ).show();

                return;
            }

            WorkoutPlanManager.DailyPlan plan;

            try {

                if (DailyQuestProgress
                        .isCompletedToday(this)) {

                    refreshSecureHome();

                    return;
                }

                plan =
                        WorkoutPlanManager.getDailyPlan(this);

            } catch (RuntimeException exception) {

                Toast.makeText(

                        this,

                        "Unable to load today's workout",

                        Toast.LENGTH_SHORT

                ).show();

                return;
            }

            // A fitness reassessment is needed if
            // an exercise cannot be safely assigned.

            if (!plan.canStart()) {

                FitnessSettingsDialogs.showFitnessDialog(

                        this,

                        this::refreshSecureHome
                );

                return;
            }

            if (!plan.isCurrentCycle(this)) {

                refreshSecureHome();

                return;
            }

            Intent intent = new Intent(

                    MainActivity.this,

                    cameraActivity.class
            );

            startActivity(intent);
        });
    }

    // =====================================
    // REFRESH DAILY QUEST
    // =====================================

    private void refreshDailyQuest() {

        if (dailyQuestCard == null) {

            return;
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        this
                );

        if (status !=
                TimeSecurityManager.Status.VALID) {

            showTimeSecurityRestriction(status);

            return;
        }

        // Recover a completed maintenance quest
        // if the app previously closed before
        // saving its reward.

        try {

            int recoveredXp =
                    DailyQuestProgress
                            .recoverMaintenanceReward(this);

            if (recoveredXp > 0) {

                updateLevelUI();

                refreshWeeklyStreak();

                if (dashboardAdapter != null) {

                    dashboardAdapter.notifyDataSetChanged();
                }

                FirebaseSyncManager
                        .requestSynchronization();
            }

        } catch (RuntimeException exception) {

            android.util.Log.e(

                    "FitXHome",

                    "Unable to recover quest reward",

                    exception
            );
        }

        WorkoutPlanManager.DailyPlan plan;

        try {

            plan =
                    WorkoutPlanManager.getDailyPlan(this);

        } catch (RuntimeException exception) {

            android.util.Log.e(

                    "FitXHome",

                    "Unable to load workout plan",

                    exception
            );

            startWorkoutButton.setEnabled(false);

            startWorkoutButton.setClickable(false);

            return;
        }

        boolean completed =
                DailyQuestProgress.isCompletedToday(this);

        boolean maintenance =
                plan.maintenance;

        // =====================================
        // MAINTENANCE LABELS
        // =====================================

        View maintenanceLabel =
                dailyQuestCard.findViewById(
                        R.id.maintenanceModeLabel
                );

        TextView questDescription =
                dailyQuestCard.findViewById(
                        R.id.questDescription
                );

        TextView questReward =
                dailyQuestCard.findViewById(
                        R.id.questXpReward
                );

        TextView maintenanceHint =
                dailyQuestCard.findViewById(
                        R.id.maintenanceQuestHint
                );

        maintenanceLabel.setVisibility(

                maintenance

                        ? View.VISIBLE

                        : View.GONE
        );

        maintenanceHint.setVisibility(

                maintenance

                        ? View.VISIBLE

                        : View.GONE
        );

        if (maintenance) {

            questDescription.setText(
                    "Complete your daily targets at your own pace."
            );

            maintenanceHint.setText(
                    "Progress saved throughout the day."
            );

        } else {

            questDescription.setText(
                    "Complete your mission. Build your streak."
            );
        }

        // =====================================
        // CURRENT XP REWARD
        // =====================================

        int rewardXp;

        if (completed) {

            rewardXp =
                    DailyQuestProgress.getTodayXp(this);

        } else if (maintenance) {

            rewardXp =
                    DailyGoalsPreferences.ON_TIME_XP;

        } else {

            rewardXp =
                    DailyGoalsPreferences
                            .getCompletionXp(this);
        }

        questReward.setText(

                "+" + rewardXp + " XP"
        );

        // =====================================
        // SQUAT ROW
        // =====================================

        bindQuestExercise(

                plan,

                plan.squat,

                R.id.questSquatName,

                R.id.questSquatTarget,

                R.id.questSquatProgress,

                R.id.squatStatus,

                completed
        );

        // =====================================
        // PUSH-UP ROW
        // =====================================

        bindQuestExercise(

                plan,

                plan.pushUp,

                R.id.questPushupName,

                R.id.questPushupTarget,

                R.id.questPushupProgress,

                R.id.pushupStatus,

                completed
        );

        // =====================================
        // PLANK ROW
        // =====================================

        bindQuestExercise(

                plan,

                plan.plank,

                R.id.questPlankName,

                R.id.questPlankTarget,

                R.id.questPlankProgress,

                R.id.plankStatus,

                completed
        );

        // =====================================
        // FINAL SECURITY VALIDATION
        // =====================================

        status =
                TimeSecurityManager.validateTime(this);

        if (status !=
                TimeSecurityManager.Status.VALID) {

            showTimeSecurityRestriction(status);

            return;
        }

        // =====================================
        // COMPLETED QUEST OVERLAY
        // =====================================

        questLockedOverlay.setVisibility(

                completed

                        ? View.VISIBLE

                        : View.GONE
        );

        startWorkoutButton.setEnabled(!completed);

        startWorkoutButton.setClickable(!completed);

        TextView startButton =
                (TextView) startWorkoutButton;

        if (completed) {

            startButton.setText(
                    "Quest Completed"
            );

            // Regular quests reset at their
            // scheduled workout start time.
            //
            // Maintenance quests reset at midnight.

            questResetTimer.setText(

                    DailyQuestProgress
                            .getResetCountdown(this)
            );

        } else if (!plan.canStart()) {

            startButton.setText(
                    "Reassess Fitness"
            );

        } else if (maintenance

                && MaintenanceProgress.hasProgress(
                this,
                plan
        )) {

            startButton.setText(
                    "Continue Daily Quest"
            );

        } else {

            startButton.setText(
                    "Start Daily Quest"
            );
        }
    }

    // =====================================
    // BIND DAILY QUEST EXERCISE
    // =====================================

    private void bindQuestExercise(

            WorkoutPlanManager.DailyPlan plan,

            WorkoutPlanManager.ExercisePlan exercise,

            int nameId,

            int targetId,

            int progressId,

            int indicatorId,

            boolean questCompleted) {

        TextView name =
                dailyQuestCard.findViewById(
                        nameId
                );

        TextView target =
                dailyQuestCard.findViewById(
                        targetId
                );

        ProgressBar progressBar =
                dailyQuestCard.findViewById(
                        progressId
                );

        View indicator =
                dailyQuestCard.findViewById(
                        indicatorId
                );

        name.setText(
                exercise.getDisplayName()
        );

        // =====================================
        // REGULAR WORKOUT
        // =====================================

        if (!plan.maintenance) {

            target.setText(
                    exercise.getTargetLabel()
            );

            target.setTextColor(

                    ContextCompatColor(
                            R.color.fitx_text_secondary
                    )
            );

            progressBar.setVisibility(
                    View.GONE
            );

            updateIndicator(

                    indicator,

                    questCompleted
            );

            return;
        }

        // =====================================
        // MAINTENANCE WORKOUT
        // =====================================

        int totalTarget =
                exercise.getTotalTarget();

        int completedAmount =
                MaintenanceProgress.getProgress(

                        this,

                        plan,

                        exercise.exerciseId
                );

        String unit =

                exercise.timed

                        ? " sec"

                        : " reps";

        target.setText(

                completedAmount

                        + " / "

                        + totalTarget

                        + unit
        );

        target.setTextColor(COLOR_GREEN);

        progressBar.setVisibility(
                View.VISIBLE
        );

        progressBar.setMax(
                Math.max(1, totalTarget)
        );

        progressBar.setProgress(
                completedAmount
        );

        boolean exerciseComplete =

                totalTarget > 0

                        && completedAmount >= totalTarget;

        updateIndicator(

                indicator,

                exerciseComplete
        );
    }

    private int ContextCompatColor(
            int colorId) {

        return androidx.core.content.ContextCompat
                .getColor(this, colorId);
    }

    // =====================================
    // DAILY QUEST INDICATORS
    // =====================================

    private void updateIndicator(
            View indicator,
            boolean completed) {

        if (indicator == null) {

            return;
        }

        if (indicator instanceof CheckBox) {

            CheckBox checkBox =
                    (CheckBox) indicator;

            checkBox.setChecked(completed);

            checkBox.setClickable(false);

            checkBox.setFocusable(false);

        } else if (indicator instanceof TextView) {

            TextView textView =
                    (TextView) indicator;

            textView.setText(
                    completed ? "✓" : "○"
            );

            textView.setTextColor(
                    completed ? COLOR_GREEN : COLOR_MUTED
            );

            textView.setGravity(Gravity.CENTER);

        } else if (indicator instanceof ImageView) {

            ImageView imageView =
                    (ImageView) indicator;

            if (completed) {

                imageView.setImageResource(
                        android.R.drawable.checkbox_on_background
                );

                imageView.setColorFilter(COLOR_GREEN);

            } else {

                imageView.setImageDrawable(null);

                imageView.clearColorFilter();
            }
        }
    }

    // =====================================
    // WEEKLY STREAK
    // =====================================

    private void refreshWeeklyStreak() {

        // Preserve the existing streak display
        // while device time is restricted.

        if (!TimeSecurityManager.canEarnRewards(
                this
        )) {

            return;
        }

        if (headerStreakCount != null) {

            int streak =
                    DailyQuestProgress.getCurrentStreak(this);

            headerStreakCount.setText(
                    String.valueOf(streak)
            );
        }

        int[] weekdayIds = {

                R.id.streakMonday,

                R.id.streakTuesday,

                R.id.streakWednesday,

                R.id.streakThursday,

                R.id.streakFriday,

                R.id.streakSaturday,

                R.id.streakSunday
        };

        String[] dayLabels = {

                "M", "T", "W", "T", "F", "S", "S"
        };

        // Use the active logical quest date
        // rather than the raw calendar date.

        String cycleKey =
                WorkoutPlanManager.getCurrentQuestKey(
                        this
                );

        Calendar firstDay =
                calendarForCycleKey(cycleKey);

        int dayOfWeek =
                firstDay.get(Calendar.DAY_OF_WEEK);

        int daysSinceMonday =
                (dayOfWeek + 5) % 7;

        firstDay.add(

                Calendar.DAY_OF_YEAR,

                -daysSinceMonday
        );

        for (int i = 0; i < 7; i++) {

            TextView indicator =
                    findViewById(weekdayIds[i]);

            if (indicator == null) {

                continue;
            }

            Calendar day =
                    (Calendar) firstDay.clone();

            day.add(
                    Calendar.DAY_OF_YEAR,
                    i
            );

            boolean completed =
                    DailyQuestProgress.isCompletedOn(

                            this,

                            day
                    );

            indicator.setText(

                    dayLabels[i]

                            + "\n"

                            + (completed ? "✓" : "○")
            );

            indicator.setTextColor(

                    completed

                            ? COLOR_GREEN

                            : COLOR_MUTED
            );
        }
    }

    // =====================================
    // CONVERT QUEST KEY TO CALENDAR
    // =====================================

    private Calendar calendarForCycleKey(
            String cycleKey) {

        Calendar calendar =
                Calendar.getInstance();

        if (cycleKey == null
                || cycleKey.isEmpty()) {

            return calendar;
        }

        try {

            String[] values =
                    cycleKey.split("-");

            if (values.length != 3) {

                return calendar;
            }

            Calendar result =
                    Calendar.getInstance();

            result.clear();

            result.setLenient(false);

            result.set(

                    Integer.parseInt(values[0]),

                    Integer.parseInt(values[1]) - 1,

                    Integer.parseInt(values[2])
            );

            result.getTimeInMillis();

            return result;

        } catch (RuntimeException exception) {

            return calendar;
        }
    }

    // =====================================
    // LEVEL AND XP
    // =====================================

    private void updateLevelUI() {

        TextView levelText =
                findViewById(R.id.levelId);

        TextView xpText =
                findViewById(R.id.xpId);

        TextView titleText =
                findViewById(R.id.titleId);

        ProgressBar progressBar =
                findViewById(R.id.xpprogressBar);

        long totalXp =
                DailyQuestProgress.getTotalXp(this);

        LevelManager.LevelProgress progress =
                LevelManager.calculate(totalXp);

        levelText.setText(
                "Level " + progress.level
        );

        titleText.setText(
                progress.title
        );

        progressBar.setMax(
                progress.xpRequired
        );

        progressBar.setProgress(
                progress.xpIntoLevel
        );

        xpText.setText(

                progress.xpIntoLevel

                        + " / "

                        + progress.xpRequired

                        + " XP"
        );
    }

    // =====================================
    // SYSTEM WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(

                findViewById(R.id.homelayout),

                (view, insets) -> {

                    Insets systemBars =
                            insets.getInsets(

                                    WindowInsetsCompat.Type
                                            .systemBars()
                            );

                    view.setPadding(

                            systemBars.left,

                            systemBars.top,

                            systemBars.right,

                            systemBars.bottom
                    );

                    return insets;
                }
        );
    }

    // =====================================
    // RESUME UI AND TIMERS
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        if (isFinishing()

                || isDestroyed()

                || homeScrollView == null) {

            return;
        }

        if (!validateActivityAccount()) {

            return;
        }

        // Validate device time before refreshing
        // time-dependent workout information.

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        this
                );

        refreshHomeUsername();

        refreshSettingsProfilePhoto();

        FirebaseSyncManager.initialize(this);

        if (status ==
                TimeSecurityManager.Status.VALID) {

            DailyReminderScheduler.refresh(this);

            FirebaseSyncManager
                    .requestSynchronization();

        } else {

            DailyReminderScheduler.cancelScheduled(
                    this
            );
        }

        refreshSecureHome();

        updateLevelUI();

        refreshNotificationBadge();

        if (dashboardAdapter != null) {

            dashboardAdapter.notifyDataSetChanged();
        }

        uiHandler.removeCallbacks(uiTicker);

        uiHandler.post(uiTicker);
    }

    // =====================================
    // PAUSE COUNTDOWN
    // =====================================

    @Override
    protected void onPause() {

        uiHandler.removeCallbacks(uiTicker);

        super.onPause();
    }

    // =====================================
    // CLEAN UP ACTIVITY CALLBACKS
    // =====================================

    @Override
    protected void onDestroy() {

        uiHandler.removeCallbacks(uiTicker);

        super.onDestroy();
    }

    // =====================================
    // NOTIFICATION UNREAD INDICATOR
    // =====================================

    private void refreshNotificationBadge() {

        if (notificationUnreadDot == null) {

            return;
        }

        int unreadCount =
                FitXNotificationStore.getUnreadCount(
                        this
                );

        notificationUnreadDot.setVisibility(

                unreadCount > 0

                        ? View.VISIBLE

                        : View.GONE
        );
    }

    // =====================================
    // DAILY GOALS WINDOW STATUS
    // =====================================

    private void refreshDailyWindowStatus() {

        if (dailyWindowStatus == null) {

            return;
        }

        TimeSecurityManager.Status status =
                TimeSecurityManager.validateTime(
                        this
                );

        if (status !=
                TimeSecurityManager.Status.VALID) {

            dailyWindowStatus.setText(
                    "Rewards temporarily restricted"
            );

            return;
        }

        boolean completed =
                DailyQuestProgress.isCompletedToday(this);

        if (completed) {

            dailyWindowStatus.setText(

                    "Quest completed · Resets in "

                            + DailyQuestProgress
                            .getResetCountdown(this)
            );

            return;
        }

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(this);

        if (plan.maintenance) {

            dailyWindowStatus.setText(

                    "Maintenance Mode · Resets in "

                            + DailyQuestProgress
                            .getResetCountdown(this)
            );

            return;
        }

        dailyWindowStatus.setText(

                DailyGoalsPreferences.getHomeStatus(
                        this
                )
        );
    }

    // =====================================
    // PRIVATE SETTINGS PROFILE PHOTO
    // =====================================

    private void refreshSettingsProfilePhoto() {

        ImageView avatar =
                findViewById(
                        R.id.settingsProfileImage
                );

        if (avatar == null) {

            return;
        }

        File photoFile =
                UserStorage.getUserFile(

                        this,

                        "fitx_profile_photo.jpg"
                );

        if (photoFile.isFile()) {

            BitmapFactory.Options bounds =
                    new BitmapFactory.Options();

            bounds.inJustDecodeBounds = true;

            BitmapFactory.decodeFile(

                    photoFile.getAbsolutePath(),

                    bounds
            );

            if (bounds.outWidth > 0

                    && bounds.outHeight > 0) {

                int sampleSize = 1;

                while (Math.max(

                        bounds.outWidth,

                        bounds.outHeight

                ) / sampleSize > 256) {

                    sampleSize *= 2;
                }

                BitmapFactory.Options options =
                        new BitmapFactory.Options();

                options.inSampleSize = sampleSize;

                Bitmap bitmap =
                        BitmapFactory.decodeFile(

                                photoFile.getAbsolutePath(),

                                options
                        );

                if (bitmap != null) {

                    GradientDrawable circle =
                            new GradientDrawable();

                    circle.setShape(
                            GradientDrawable.OVAL
                    );

                    circle.setColor(
                            Color.rgb(43, 54, 49)
                    );

                    avatar.setBackground(circle);

                    avatar.setClipToOutline(true);

                    avatar.setPadding(0, 0, 0, 0);

                    avatar.setImageTintList(null);

                    avatar.setScaleType(
                            ImageView.ScaleType.CENTER_CROP
                    );

                    avatar.setImageBitmap(bitmap);

                    return;
                }
            }
        }

        // Restore the default private profile icon.

        avatar.setClipToOutline(false);

        avatar.setBackgroundResource(
                R.drawable.bg_fitx_settings_icon
        );

        int padding = Math.round(

                13 * getResources()

                        .getDisplayMetrics().density
        );

        avatar.setPadding(

                padding,

                padding,

                padding,

                padding
        );

        avatar.setScaleType(
                ImageView.ScaleType.CENTER_INSIDE
        );

        avatar.setImageResource(
                android.R.drawable.ic_menu_myplaces
        );

        avatar.setImageTintList(

                ColorStateList.valueOf(COLOR_GREEN)
        );
    }

    // =====================================
    // OPEN ACCOUNT DELETION RECOVERY
    // =====================================

    private void openDeletionRecovery() {

        uiHandler.removeCallbacks(uiTicker);

        Intent intent = new Intent(

                this,

                AccountDeletionRecoveryActivity.class
        );

        intent.setFlags(

                Intent.FLAG_ACTIVITY_NEW_TASK

                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }
}