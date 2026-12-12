package com.ridvan.fitx;

import android.content.Intent;
import android.content.SharedPreferences;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import android.view.View;

import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;


import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;


import java.util.Calendar;

public class MainActivity extends AppCompatActivity {

    // =====================================
    // HOME DASHBOARD
    // =====================================

    private ScrollView homeScrollView;


    private DashboardAdapter dashboardAdapter;

    private android.widget.HorizontalScrollView
            missionCarousel;

    private LinearLayout missionCarouselContainer;

    private int carouselPage = 0;

    private boolean carouselTouching = false;

    private final Runnable carouselSnap = () -> {

        if (missionCarousel == null
                || carouselTouching
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        int maxScroll =
                getCarouselMaxScroll();

        int target =

                missionCarousel.getScrollX()
                        >= maxScroll / 2f

                        ? maxScroll

                        : 0;

        if (missionCarousel.getScrollX() != target) {

            missionCarousel.smoothScrollTo(
                    target,
                    0
            );
        }
    };

    // =====================================
    // DAILY QUEST VIEWS
    // =====================================

    private View dailyQuestCard;
    private View startWorkoutButton;
    private View questLockedOverlay;

    private TextView questResetTimer;
    private TextView dailyStreakCount;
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


    private static final int COLOR_SELECTED =
            Color.rgb(83, 237, 141);

    private static final int COLOR_UNSELECTED =
            Color.rgb(146, 151, 158);

    private static final int COLOR_GREEN =
            Color.rgb(83, 237, 141);


    // PRIMARY NAVIGATION ACTIVITY RESULTS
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

                    openProfile();
                }
            }
    );

    private final ActivityResultLauncher<Intent>
            profileLauncher = registerForActivityResult(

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

                if ("leaderboard".equals(destination)) {

                    openLeaderboard();

                } else if (
                        LeaderboardActivity.DESTINATION_HOME
                                .equals(destination)) {

                    showHome();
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


        setupNavigation();


        setupProfile();


        setupDashboard();

        setupDailyQuest();

        updateLevelUI();

        refreshHomeUsername();

        refreshNotificationBadge();

        refreshSecureHome();

        setupWindowInsets();
    }


        // =====================================
        // VALIDATE ACTIVITY ACCOUNT
        // =====================================

        private boolean validateActivityAccount () {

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

        private void openAuthentication () {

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
        // THREE-ITEM BOTTOM NAVIGATION
        // =====================================

        private void setupNavigation () {

            LinearLayout homeSelection =
                    findViewById(R.id.homeSelection);

            LinearLayout settingsSelection =
                    findViewById(R.id.settingsSelection);

            LinearLayout leaderboardSelection =
                    findViewById(R.id.leaderboardSelection);

            homeSelection.setBackgroundResource(
                    R.drawable.bg_nav_selected
            );

            settingsSelection.setBackground(null);

            leaderboardSelection.setBackground(null);

            ImageView homeIcon =
                    findViewById(R.id.homeIcon);

            ImageView settingsIcon =
                    findViewById(R.id.settingsIcon);

            ImageView leaderboardIcon =
                    findViewById(R.id.leaderboardIcon);

            TextView homeText =
                    findViewById(R.id.homeText);

            TextView settingsText =
                    findViewById(R.id.settingsText);

            TextView leaderboardText =
                    findViewById(R.id.leaderboardText);

            homeIcon.setImageTintList(null);
            settingsIcon.setImageTintList(null);
            leaderboardIcon.setImageTintList(null);

            homeIcon.setColorFilter(COLOR_SELECTED);
            homeText.setTextColor(COLOR_SELECTED);

            settingsIcon.setColorFilter(COLOR_UNSELECTED);
            settingsText.setTextColor(COLOR_UNSELECTED);

            leaderboardIcon.setColorFilter(COLOR_UNSELECTED);
            leaderboardText.setTextColor(COLOR_UNSELECTED);

            View navHome = findViewById(R.id.navHome);

            View navSettings = findViewById(R.id.navSettings);

            View navLeaderboard =
                    findViewById(R.id.navLeaderboard);

            navHome.setSelected(true);
            navSettings.setSelected(false);
            navLeaderboard.setSelected(false);

            navHome.setOnClickListener(
                    view -> showHome()
            );

            navSettings.setOnClickListener(
                    view -> openProfile()
            );

            navLeaderboard.setOnClickListener(
                    view -> openLeaderboard()
            );
        }

        // =====================================
        // SHOW HOME
        // =====================================

        private void showHome () {

            if (!validateActivityAccount()) {

                return;
            }

            homeScrollView.setVisibility(View.VISIBLE);

            refreshHomeUsername();

            refreshSecureHome();

            refreshNotificationBadge();

            updateLevelUI();

            if (dashboardAdapter != null) {

                dashboardAdapter.refreshDashboardCards();
            }
        }

        // =====================================
        // OPEN PROFILE
        // =====================================

        private void openProfile () {

            if (isFinishing() || isDestroyed()
                    || !validateActivityAccount()) {

                return;
            }

            Intent intent = new Intent(
                    this,
                    ProfileActivity.class
            );

            profileLauncher.launch(intent);

            if (android.os.Build.VERSION.SDK_INT < 34) {

                overridePendingTransition(0, 0);
            }
        }

        // =====================================
        // OPEN LEADERBOARD
        // =====================================

        private void openLeaderboard () {

            if (isFinishing() || isDestroyed()
                    || !validateActivityAccount()) {

                return;
            }

            Intent intent = new Intent(
                    this,
                    LeaderboardActivity.class
            );

            leaderboardLauncher.launch(intent);

            if (android.os.Build.VERSION.SDK_INT < 34) {

                overridePendingTransition(0, 0);
            }
        }
        // =====================================
        // HOME PROFILE AND NOTIFICATIONS
        // =====================================

        private void setupProfile () {

            View profileCard =
                    findViewById(R.id.profileCard);

            View notificationBellButton =
                    findViewById(R.id.notificationBellButton);

            notificationUnreadDot =
                    findViewById(R.id.notificationUnreadDot);

            dailyStreakCount =
                    findViewById(R.id.dailyStreakCount);

            profileCard.setOnClickListener(
                    view -> openProfile()
            );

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
        // REFRESH ACCOUNT-SPECIFIC USERNAME
        // =====================================

        private void refreshHomeUsername () {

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

        private void setupDashboard () {

            missionCarousel =
                    findViewById(R.id.missionCarousel);

            missionCarouselContainer =
                    findViewById(R.id.missionCarouselContainer);

            View missionCard =
                    findViewById(R.id.dailyQuestCard);

            View freestyleCard =
                    findViewById(R.id.freestyleCard);

            View activityCard =
                    findViewById(R.id.activityStatsCard);

            dashboardAdapter =
                    new DashboardAdapter(this);

            dashboardAdapter.attach(
                    activityCard,
                    freestyleCard
            );

            // RESPONSIVE CAROUSEL WIDTH

            missionCarousel.addOnLayoutChangeListener(

                    (view, left, top, right, bottom,
                     oldLeft, oldTop, oldRight, oldBottom) -> {

                        int viewportWidth =
                                right - left;

                        if (viewportWidth <= 0) {

                            return;
                        }

                        int cardWidth = Math.max(

                                1,

                                viewportWidth
                                        - missionCarouselContainer
                                        .getPaddingLeft()
                                        - missionCarouselContainer
                                        .getPaddingRight()
                        );

                        boolean resizeNeeded =

                                missionCard.getLayoutParams().width
                                        != cardWidth

                                        || freestyleCard.getLayoutParams().width
                                        != cardWidth;

                        if (resizeNeeded) {

                            setCarouselCardWidth(
                                    missionCard,
                                    cardWidth
                            );

                            setCarouselCardWidth(
                                    freestyleCard,
                                    cardWidth
                            );
                        }
                    }
            );

            // TRACK HORIZONTAL SWIPES

            missionCarousel.setOnScrollChangeListener(

                    (view, scrollX, scrollY,
                     oldScrollX, oldScrollY) -> {

                        int maxScroll =
                                getCarouselMaxScroll();

                        if (maxScroll > 0) {

                            int page =
                                    scrollX >= maxScroll / 2f
                                            ? 1
                                            : 0;

                            if (carouselPage != page) {

                                carouselPage = page;

                                updateCarouselIndicators();
                            }
                        }

                        if (!carouselTouching) {

                            scheduleCarouselSnap();
                        }
                    }
            );

            // WAIT UNTIL THE USER RELEASES THE CAROUSEL

            missionCarousel.setOnTouchListener(

                    (view, event) -> {

                        switch (event.getActionMasked()) {

                            case android.view.MotionEvent.ACTION_DOWN:
                            case android.view.MotionEvent.ACTION_MOVE:

                                carouselTouching = true;

                                uiHandler.removeCallbacks(
                                        carouselSnap
                                );

                                break;

                            case android.view.MotionEvent.ACTION_UP:
                            case android.view.MotionEvent.ACTION_CANCEL:

                                carouselTouching = false;

                                scheduleCarouselSnap();

                                break;
                        }

                        return false;
                    }
            );

            updateCarouselIndicators();
        }

        // =====================================
        // RESPONSIVE CARD WIDTH
        // =====================================

        private void setCarouselCardWidth (
                View card,
        int width){

            android.view.ViewGroup.LayoutParams params =
                    card.getLayoutParams();

            if (params.width != width) {

                params.width = width;

                card.setLayoutParams(params);
            }
        }

        // =====================================
        // CAROUSEL SCROLL LIMIT
        // =====================================

        private int getCarouselMaxScroll () {

            if (missionCarousel == null
                    || missionCarouselContainer == null) {

                return 0;
            }

            return Math.max(

                    0,

                    missionCarouselContainer.getWidth()
                            - missionCarousel.getWidth()
            );
        }

        // =====================================
        // SNAP TO NEAREST CARD
        // =====================================

        private void scheduleCarouselSnap () {

            uiHandler.removeCallbacks(carouselSnap);

            uiHandler.postDelayed(
                    carouselSnap,
                    150L
            );
        }

        // =====================================
        // CAROUSEL INDICATORS
        // =====================================

        private void updateCarouselIndicators () {

            View missionIndicator =
                    findViewById(R.id.missionIndicator);

            View freestyleIndicator =
                    findViewById(R.id.freestyleIndicator);

            styleCarouselIndicator(
                    missionIndicator,
                    carouselPage == 0
            );

            styleCarouselIndicator(
                    freestyleIndicator,
                    carouselPage == 1
            );
        }

        private void styleCarouselIndicator (
                View indicator,
        boolean selected){

            if (indicator == null) {

                return;
            }

            GradientDrawable dot =
                    new GradientDrawable();

            dot.setShape(
                    GradientDrawable.OVAL
            );

            dot.setColor(

                    ContextCompatColor(

                            selected
                                    ? R.color.fitx_green
                                    : R.color.fitx_text_disabled
                    )
            );

            indicator.setBackground(dot);
        }
        // =====================================
        // SECURE HOME REFRESH
        // =====================================

        private void refreshSecureHome () {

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

                    DailyReminderScheduler.cancelScheduled(this);

                    if (dashboardAdapter != null) {

                        dashboardAdapter.refreshDashboardCards();
                    }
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

                        dashboardAdapter.refreshDashboardCards();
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

        private void showTimeSecurityRestriction (
                TimeSecurityManager.Status status){

            if (dailyQuestCard == null) {

                return;
            }

            View questContent =
                    dailyQuestCard.findViewById(R.id.questContent);

            questContent.setVisibility(View.VISIBLE);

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
                questDescription.setVisibility(View.VISIBLE);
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

        private void setupDailyQuest () {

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

        private void refreshDailyQuest () {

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

                        dashboardAdapter.refreshDashboardCards();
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

            if (!plan.canStart() && !completed) {

                questDescription.setVisibility(View.VISIBLE);

                questDescription.setText(
                        "Review your fitness level to continue."
                );

            } else {

                questDescription.setVisibility(View.GONE);
            }

            maintenanceHint.setText(
                    "Progress saved throughout the day."
            );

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

            View questContent =
                    dailyQuestCard.findViewById(R.id.questContent);

            questContent.setVisibility(
                    completed
                            ? View.INVISIBLE
                            : View.VISIBLE
            );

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

                startButton.setText("Mission Completed");

                questResetTimer.setText(
                        DailyQuestProgress.getResetCountdown(this)
                );

            } else if (!plan.canStart()) {

                startButton.setText("Reassess Fitness");

            } else {

                startButton.setText("Start");
            }
        }
        // =====================================
        // BIND DAILY QUEST EXERCISE
        // =====================================

        private void bindQuestExercise (

                WorkoutPlanManager.DailyPlan plan,

                WorkoutPlanManager.ExercisePlan exercise,

        int nameId,

        int targetId,

        int progressId,

        int indicatorId,

        boolean questCompleted){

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

        private int ContextCompatColor (
        int colorId){

            return androidx.core.content.ContextCompat
                    .getColor(this, colorId);
        }

        // =====================================
        // DAILY QUEST INDICATORS
        // =====================================

        private void updateIndicator (
                View indicator,
        boolean completed){

            if (indicator == null) {

                return;
            }

            indicator.setBackgroundResource(

                    completed

                            ? R.drawable.bg_design4_mission_checked

                            : R.drawable.bg_design4_mission_unchecked
            );

            if (indicator instanceof TextView) {

                ((TextView) indicator).setText("");
            }

            indicator.setContentDescription(
                    completed
                            ? "Completed"
                            : "Not completed"
            );
        }
        // =====================================
        // WEEKLY STREAK
        // =====================================

        private void refreshWeeklyStreak () {

            // Preserve the existing streak display
            // while device time is restricted.

            if (!TimeSecurityManager.canEarnRewards(
                    this
            )) {

                return;
            }

            if (dailyStreakCount != null) {

                int streak =
                        DailyQuestProgress.getCurrentStreak(this);

                dailyStreakCount.setText(
                        streak + (streak == 1
                                ? " day"
                                : " days")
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

                    "Monday",
                    "Tuesday",
                    "Wednesday",
                    "Thursday",
                    "Friday",
                    "Saturday",
                    "Sunday"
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

                updateIndicator(indicator, completed);

                indicator.setContentDescription(
                        dayLabels[i]
                                + (completed
                                ? " completed"
                                : " not completed")
                );
            }
        }

        // =====================================
        // CONVERT QUEST KEY TO CALENDAR
        // =====================================

        private Calendar calendarForCycleKey (
                String cycleKey){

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

        private void updateLevelUI () {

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

        private void setupWindowInsets () {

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
        protected void onResume () {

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

                dashboardAdapter.refreshDashboardCards();
            }

            uiHandler.removeCallbacks(uiTicker);

            uiHandler.post(uiTicker);
        }

        // =====================================
        // PAUSE COUNTDOWN
        // =====================================

        @Override
        protected void onPause () {

            uiHandler.removeCallbacks(uiTicker);

            uiHandler.removeCallbacks(carouselSnap);

            carouselTouching = false;

            super.onPause();
        }

        // =====================================
        // CLEAN UP ACTIVITY CALLBACKS
        // =====================================

        @Override
        protected void onDestroy () {

            uiHandler.removeCallbacks(uiTicker);

            uiHandler.removeCallbacks(carouselSnap);

            if (dashboardAdapter != null) {

                dashboardAdapter.detach();
                dashboardAdapter = null;
            }

            super.onDestroy();
        }

        // =====================================
        // NOTIFICATION UNREAD INDICATOR
        // =====================================

        private void refreshNotificationBadge () {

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

        private void refreshDailyWindowStatus () {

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

                        "Mission completed · Resets in "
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
                    DailyGoalsPreferences.getHomeStatus(this)
                            .replace("Daily Quest", "Daily Mission")
                            .replace("Daily quest", "Daily mission")
                            .replace("Quest", "Mission")
                            .replace("quest", "mission")
            );
        }



        // =====================================
        // OPEN ACCOUNT DELETION RECOVERY
        // =====================================

        private void openDeletionRecovery () {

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
