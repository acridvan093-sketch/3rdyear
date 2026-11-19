
package com.ridvan.fitx;

import android.content.Intent;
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
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Calendar;

public class MainActivity extends AppCompatActivity {

    // =====================================
    // HOME AND DASHBOARD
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

    // =====================================
    // NAVIGATION VIEWS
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

    private static final int COLOR_ORANGE =
            Color.rgb(255, 121, 0);

    private static final int COLOR_MUTED =
            Color.rgb(153, 153, 153);

    // =====================================
    // COUNTDOWN REFRESH
    // =====================================

    private final Handler uiHandler =
            new Handler(Looper.getMainLooper());

    private final Runnable uiTicker =
            new Runnable() {

                @Override
                public void run() {

                    refreshDailyQuest();
                    refreshWeeklyStreak();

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

        setContentView(R.layout.activity_main);

        homeScrollView =
                findViewById(R.id.homeScrollView);

        settingsPlaceholder =
                findViewById(R.id.settingsPlaceholder);

        setupNavigation();
        setupProfile();
        setupDashboard();
        setupDailyQuest();
        updateLevelUI();
        refreshWeeklyStreak();
        setupWindowInsets();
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

        updateNavigationSelection(true);

        refreshDailyQuest();
        refreshWeeklyStreak();
        updateLevelUI();

        if (dashboardAdapter != null) {

            dashboardAdapter.notifyDataSetChanged();
        }
    }

    // =====================================
    // SHOW SETTINGS
    // =====================================

    private void showSettings() {

        homeScrollView.setVisibility(View.GONE);

        settingsPlaceholder.setVisibility(View.VISIBLE);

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
    // PROFILE HEADER
    // =====================================

    private void setupProfile() {

        View profileCard =
                findViewById(R.id.profileCard);

        View notificationIcon =
                findViewById(R.id.notificationIcon);

        headerStreakCount =
                findViewById(R.id.headerStreakCount);

        profileCard.setOnClickListener(
                view -> showSettings()
        );

        notificationIcon.setOnClickListener(view -> {

            Toast.makeText(
                    this,
                    "Notifications coming soon",
                    Toast.LENGTH_SHORT
            ).show();
        });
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

            // Additional safety check.
            // The UI button cannot bypass
            // today's completion lock.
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

        // Lock the entire Daily Quest card
        // after completing today's workout.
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
                            ? COLOR_ORANGE
                            : COLOR_MUTED
            );

            textView.setGravity(Gravity.CENTER);

        } else if (indicator instanceof ImageView) {

            ImageView imageView =
                    (ImageView) indicator;

            if (completed) {

                imageView.setImageResource(
                        android.R.drawable
                                .checkbox_on_background
                );

                imageView.setColorFilter(
                        COLOR_ORANGE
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
                    dayLabels[i] +
                            "\n" +
                            (completed ? "✓" : "○")
            );

            indicator.setTextColor(
                    completed
                            ? COLOR_ORANGE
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

        // Read real saved XP instead of
        // the previous hardcoded 100 XP.
        int totalXp =
                DailyQuestProgress.getTotalXp(this);

        int level = 1;
        int remainingXp = totalXp;
        int xpCap = 100;

        // Preserve your original
        // level-up calculation.
        while (remainingXp >= xpCap &&
                level < 10) {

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
                Math.min(remainingXp, xpCap)
        );

        xpText.setText(
                Math.min(remainingXp, xpCap) +
                        " / " +
                        xpCap +
                        " XP"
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

        refreshDailyQuest();
        refreshWeeklyStreak();
        updateLevelUI();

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
    // BACK BUTTON FROM SETTINGS
    // =====================================

    @Override
    public void onBackPressed() {

        if (settingsPlaceholder != null &&
                settingsPlaceholder.getVisibility()
                        == View.VISIBLE) {

            showHome();

        } else {

            super.onBackPressed();
        }
    }
}
