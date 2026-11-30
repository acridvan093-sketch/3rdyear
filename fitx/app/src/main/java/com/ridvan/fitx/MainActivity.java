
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

            refreshDailyQuest();
            refreshWeeklyStreak();
            refreshDailyWindowStatus();
            refreshNotificationBadge();

            uiHandler.postDelayed(this, 1000L);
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
        // CHECK AUTHENTICATED USER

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
        refreshWeeklyStreak();
        refreshHomeUsername();
        refreshNotificationBadge();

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
    // SAVE SCREEN STATE
    // =====================================

    @Override
    protected void onSaveInstanceState(Bundle outState) {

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

        // Open Leaderboard as a separate activity.
        // Internet availability is checked inside
        // LeaderboardActivity.

        navLeaderboard.setOnClickListener(view -> {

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

        homeScrollView.setVisibility(View.VISIBLE);

        settingsPlaceholder.setVisibility(View.GONE);

        settingsBackCallback.setEnabled(false);

        updateNavigationSelection(true);

        refreshHomeUsername();
        refreshDailyQuest();
        refreshDailyWindowStatus();
        refreshWeeklyStreak();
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
    // REFRESH PROFILE USERNAME
    // =====================================

    // =====================================
// REFRESH ACCOUNT-SPECIFIC USERNAME
// =====================================

    private void refreshHomeUsername() {

        SharedPreferences preferences =
                UserStorage.getPreferences(
                        this,
                        "fitx_profile"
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

        greeting.setText("Hey, " + username + "!");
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

            if (DailyQuestProgress.isCompletedToday(this)) {

                refreshDailyQuest();

                return;
            }

            WorkoutPlanManager.DailyPlan plan;

            try {

                plan = WorkoutPlanManager.getDailyPlan(this);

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

                        this::refreshDailyQuest
                );

                return;
            }

            Intent intent = new Intent(

                    MainActivity.this,

                    cameraActivity.class
            );

            startActivity(intent);
        });

        refreshDailyQuest();
    }

    // =====================================
    // REFRESH DAILY QUEST
    // =====================================

    private void refreshDailyQuest() {

        if (dailyQuestCard == null) {

            return;
        }

        // Recover a completed maintenance quest
        // if the app previously closed before
        // saving the reward.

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

            plan = WorkoutPlanManager.getDailyPlan(this);

        } catch (RuntimeException exception) {

            android.util.Log.e(

                    "FitXHome",

                    "Unable to load workout plan",

                    exception
            );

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

            rewardXp = 25;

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

            questResetTimer.setText(
                    DailyQuestProgress.getResetCountdown()
            );

        } else if (!plan.canStart()) {

            startButton.setText(
                    "Reassess Fitness"
            );

        } else if (maintenance &&

                MaintenanceProgress.hasProgress(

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
                totalTarget > 0 &&

                        completedAmount >= totalTarget;

        updateIndicator(

                indicator,

                exerciseComplete
        );
    }

    private int ContextCompatColor(int colorId) {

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

            CheckBox checkBox = (CheckBox) indicator;

            checkBox.setChecked(completed);
            checkBox.setClickable(false);
            checkBox.setFocusable(false);

        } else if (indicator instanceof TextView) {

            TextView textView = (TextView) indicator;

            textView.setText(
                    completed ? "✓" : "○"
            );

            textView.setTextColor(
                    completed ? COLOR_GREEN : COLOR_MUTED
            );

            textView.setGravity(Gravity.CENTER);

        } else if (indicator instanceof ImageView) {

            ImageView imageView = (ImageView) indicator;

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

        Calendar firstDay = Calendar.getInstance();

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

            day.add(Calendar.DAY_OF_YEAR, i);

            boolean completed =
                    DailyQuestProgress.isCompletedOn(
                            this,
                            day
                    );

            indicator.setText(
                    dayLabels[i] + "\n"
                            + (completed ? "✓" : "○")
            );

            indicator.setTextColor(
                    completed ? COLOR_GREEN : COLOR_MUTED
            );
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

        // Retrieve lifetime XP.

        long totalXp =
                DailyQuestProgress.getTotalXp(this);

        // Calculate centralized level information.

        LevelManager.LevelProgress progress =
                LevelManager.calculate(totalXp);

        // Display level.

        levelText.setText(
                "Level " + progress.level
        );

        // Display current title.

        titleText.setText(
                progress.title
        );

        // Update XP progress bar.

        progressBar.setMax(
                progress.xpRequired
        );

        progressBar.setProgress(
                progress.xpIntoLevel
        );

        // Display XP required for next level.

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


    // =====================================
// RESUME UI AND TIMERS
// =====================================

    @Override
    protected void onResume() {

        super.onResume();

        if (isFinishing() || isDestroyed()
                || homeScrollView == null) {

            return;
        }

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

        DailyReminderScheduler.refresh(this);

        refreshHomeUsername();
        refreshSettingsProfilePhoto();
        FirebaseSyncManager.initialize(this);

        FirebaseSyncManager.requestSynchronization();

        refreshDailyQuest();
        refreshWeeklyStreak();
        updateLevelUI();
        refreshDailyWindowStatus();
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
    // NOTIFICATION UNREAD INDICATOR
    // =====================================

    private void refreshNotificationBadge() {

        if (notificationUnreadDot == null) {
            return;
        }

        int unreadCount =
                FitXNotificationStore.getUnreadCount(this);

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

        if (DailyQuestProgress.isCompletedToday(this)) {

            dailyWindowStatus.setText(
                    "Daily Quest completed today ✓"
            );

            return;
        }

        WorkoutPlanManager.DailyPlan plan =
                WorkoutPlanManager.getDailyPlan(this);

        if (plan.maintenance) {

            dailyWindowStatus.setText(

                    "Maintenance Mode · Resets in "

                            + DailyQuestProgress
                            .getResetCountdown()
            );

            return;
        }

        dailyWindowStatus.setText(

                DailyGoalsPreferences.getHomeStatus(this)
        );
    }

    // =====================================
    // PRIVATE SETTINGS PROFILE PHOTO
    // =====================================

    private void refreshSettingsProfilePhoto() {

        ImageView avatar =
                findViewById(R.id.settingsProfileImage);

        if (avatar == null) {
            return;
        }

        File photoFile = UserStorage.getUserFile(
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

                    circle.setShape(GradientDrawable.OVAL);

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
}
