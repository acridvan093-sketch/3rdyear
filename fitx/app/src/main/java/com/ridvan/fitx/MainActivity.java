
package com.ridvan.fitx;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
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
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Calendar;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;

import java.io.File;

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

    // Notification Center unread indicator.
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

        // Permanent FitX Design 3 Dark Mode.

        AppCompatDelegate.setDefaultNightMode(
                AppCompatDelegate.MODE_NIGHT_YES
        );

        super.onCreate(savedInstanceState);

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

        // Restore Settings tab after recreation.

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
    // BOTTOM NAVIGATION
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

        navHome.setOnClickListener(
                view -> showHome()
        );

        navSettings.setOnClickListener(
                view -> showSettings()
        );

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

            homeIcon.setColorFilter(
                    COLOR_SELECTED
            );

            homeText.setTextColor(
                    COLOR_SELECTED
            );

            settingsIcon.setColorFilter(
                    COLOR_UNSELECTED
            );

            settingsText.setTextColor(
                    COLOR_UNSELECTED
            );

        } else {

            settingsSelection.setBackgroundResource(
                    R.drawable.bg_nav_selected
            );

            homeSelection.setBackground(null);

            settingsIcon.setColorFilter(
                    COLOR_SELECTED
            );

            settingsText.setTextColor(
                    COLOR_SELECTED
            );

            homeIcon.setColorFilter(
                    COLOR_UNSELECTED
            );

            homeText.setTextColor(
                    COLOR_UNSELECTED
            );
        }
    }

    // =====================================
    // HOME PROFILE HEADER AND NOTIFICATIONS
    // =====================================

    private void setupProfile() {

        View profileCard =
                findViewById(R.id.profileCard);

        View notificationBellButton =
                findViewById(
                        R.id.notificationBellButton
                );

        notificationUnreadDot =
                findViewById(
                        R.id.notificationUnreadDot
                );

        headerStreakCount =
                findViewById(R.id.headerStreakCount);

        // Existing Home -> Settings navigation.

        profileCard.setOnClickListener(
                view -> showSettings()
        );

        // Open the Notification Center.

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

        // =================================
        // PROFILE
        // =================================

        profileRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    ProfileActivity.class
            );

            startActivity(intent);
        });

        // =================================
        // WORKOUT PREFERENCES
        // =================================

        workoutRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    WorkoutPreferencesActivity.class
            );

            startActivity(intent);
        });

        // =================================
        // DAILY GOALS AND REMINDERS
        // =================================

        goalsRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    DailyGoalsActivity.class
            );

            startActivity(intent);
        });

        // =================================
        // PRIVACY AND DATA
        // =================================

        privacyRow.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    PrivacyDataActivity.class
            );

            startActivity(intent);
        });

        // =================================
        // ABOUT FITX
        // =================================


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

    private void refreshHomeUsername() {

        SharedPreferences preferences =
                getSharedPreferences(
                        "fitx_profile",
                        MODE_PRIVATE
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
    // LOWER DASHBOARD CAROUSEL
    // =====================================

    private void setupDashboard() {

        dashboardRecyclerView =
                findViewById(
                        R.id.dashboardRecyclerView
                );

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

            // Prevent reopening a completed quest.

            if (DailyQuestProgress.isCompletedToday(this)) {

                refreshDailyQuest();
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

        boolean completed =
                DailyQuestProgress.isCompletedToday(this);

        updateIndicator(
                dailyQuestCard.findViewById(
                        R.id.squatStatus
                ),
                completed
        );

        updateIndicator(
                dailyQuestCard.findViewById(
                        R.id.pushupStatus
                ),
                completed
        );

        updateIndicator(
                dailyQuestCard.findViewById(
                        R.id.plankStatus
                ),
                completed
        );

        // Show lock after completion.

        questLockedOverlay.setVisibility(
                completed
                        ? View.VISIBLE
                        : View.GONE
        );

        startWorkoutButton.setEnabled(!completed);
        startWorkoutButton.setClickable(!completed);

        if (completed) {

            questResetTimer.setText(
                    DailyQuestProgress.getResetCountdown()
            );
        }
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
                    completed
                            ? COLOR_GREEN
                            : COLOR_MUTED
            );

            textView.setGravity(
                    Gravity.CENTER
            );

        } else if (indicator instanceof ImageView) {

            ImageView imageView =
                    (ImageView) indicator;

            if (completed) {

                imageView.setImageResource(
                        android.R.drawable
                                .checkbox_on_background
                );

                imageView.setColorFilter(
                        COLOR_GREEN
                );

            } else {

                imageView.setImageDrawable(null);
                imageView.clearColorFilter();
            }
        }
    }

    // =====================================
    // UPDATE WEEKLY STREAK
    // =====================================

    private void refreshWeeklyStreak() {

        if (headerStreakCount != null) {

            int streak =
                    DailyQuestProgress.getCurrentStreak(
                            this
                    );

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

        Calendar firstDay =
                Calendar.getInstance();

        // Move to Monday of the current week.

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
                    findViewById(
                            weekdayIds[i]
                    );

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

        int totalXp =
                DailyQuestProgress.getTotalXp(this);

        int level = 1;
        int remainingXp = totalXp;
        int xpCap = 100;

        // Preserve the existing level calculation.

        while (remainingXp >= xpCap
                && level < 10) {

            remainingXp -= xpCap;
            level++;

            xpCap += xpCap / 3;
        }

        String title;

        if (level <= 2) {

            title = "Fitness Rookie";

        } else if (level <= 4) {

            title = "Beginner";

        } else if (level <= 6) {

            title = "Intermediate";

        } else if (level <= 8) {

            title = "Pro";

        } else {

            title = "Expert";
        }

        levelText.setText(
                "Level " + level
        );

        titleText.setText(title);

        progressBar.setMax(xpCap);

        progressBar.setProgress(
                Math.min(
                        remainingXp,
                        xpCap
                )
        );

        xpText.setText(
                Math.min(remainingXp, xpCap)
                        + " / "
                        + xpCap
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

        // Maintain scheduled reminders.

        DailyReminderScheduler.refresh(this);

        refreshHomeUsername();
        refreshSettingsProfilePhoto();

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
    // PAUSE COUNTDOWN REFRESH
    // =====================================

    @Override
    protected void onPause() {

        uiHandler.removeCallbacks(uiTicker);

        super.onPause();
    }

    // =====================================
    // HOME NOTIFICATION UNREAD INDICATOR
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

        } else {

            dailyWindowStatus.setText(
                    DailyGoalsPreferences.getHomeStatus(this)
            );
        }
    }

    private void refreshSettingsProfilePhoto() {

        ImageView avatar =
                findViewById(R.id.settingsProfileImage);

        if (avatar == null) {
            return;
        }

        File photoFile = new File(
                getFilesDir(),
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

            if (bounds.outWidth > 0 &&
                    bounds.outHeight > 0) {

                // Load a small bitmap for the 58dp avatar,
                // rather than decoding a full-resolution photo.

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

        // No saved photo: restore the original
        // FitX mint-green profile icon.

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
