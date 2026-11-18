package com.ridvan.fitx;

import android.graphics.Color;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewpager2.widget.ViewPager2;

public class MainActivity extends AppCompatActivity {

    private ViewPager2 dashboardViewPager;
    private DashboardAdapter dashboardAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_main);

        // =====================================
        // BOTTOM NAVIGATION
        // =====================================

        LinearLayout homeSelection =
                findViewById(R.id.homeSelection);

        LinearLayout settingsSelection =
                findViewById(R.id.settingsSelection);

        ImageView homeIcon =
                findViewById(R.id.homeIcon);

        ImageView settingsIcon =
                findViewById(R.id.settingsIcon);

        TextView homeText =
                findViewById(R.id.homeText);

        TextView settingsText =
                findViewById(R.id.settingsText);

        LinearLayout navHome =
                findViewById(R.id.navHome);

        LinearLayout navSettings =
                findViewById(R.id.navSettings);

        // =====================================
        // HOME NAVIGATION
        // =====================================

        navHome.setOnClickListener(v -> {

            homeSelection.setBackgroundResource(
                    R.drawable.bg_nav_selected
            );

            settingsSelection.setBackground(null);

            homeIcon.setColorFilter(
                    Color.parseColor("#171717")
            );

            homeText.setTextColor(
                    Color.parseColor("#171717")
            );

            settingsIcon.setColorFilter(
                    Color.parseColor("#A3A3A3")
            );

            settingsText.setTextColor(
                    Color.parseColor("#A3A3A3")
            );
        });

        // =====================================
        // SETTINGS NAVIGATION
        // =====================================

        navSettings.setOnClickListener(v -> {

            settingsSelection.setBackgroundResource(
                    R.drawable.bg_nav_selected
            );

            homeSelection.setBackground(null);

            settingsIcon.setColorFilter(
                    Color.parseColor("#171717")
            );

            settingsText.setTextColor(
                    Color.parseColor("#171717")
            );

            homeIcon.setColorFilter(
                    Color.parseColor("#A3A3A3")
            );

            homeText.setTextColor(
                    Color.parseColor("#A3A3A3")
            );
        });

        // =====================================
        // SWIPEABLE DASHBOARD
        // =====================================

        dashboardViewPager =
                findViewById(R.id.dashboardViewPager);

        // Updated adapter constructor.
        // DashboardAdapter handles the
        // Start Workout button internally.
        dashboardAdapter =
                new DashboardAdapter(this);

        dashboardViewPager.setAdapter(
                dashboardAdapter
        );

        // =====================================
        // LEVEL AND XP SYSTEM
        // EXISTING TEMPORARY LOGIC
        // =====================================

        TextView leveltext =
                findViewById(R.id.levelId);

        TextView xptext =
                findViewById(R.id.xpId);

        TextView titletext =
                findViewById(R.id.titleId);

        ProgressBar progressBar =
                findViewById(R.id.xpprogressBar);

        int level = 1;

        String title;

        int xp = 100;
        int xpcap = 100;

        // Level calculation.
        while (xp >= xpcap && level < 10) {

            xp = xp - xpcap;

            level++;

            xpcap = xpcap + (xpcap / 3);
        }

        // =====================================
        // FITNESS RANK
        // =====================================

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

        leveltext.setText(
                "Level " + level
        );

        titletext.setText(title);

        // =====================================
        // XP PROGRESS BAR
        // =====================================

        progressBar.setMax(xpcap);

        progressBar.setProgress(xp);

        if (xp <= xpcap) {

            xptext.setText(
                    xp + "/" + xpcap
            );

        } else {

            xptext.setText(
                    xpcap + "/" + xpcap
            );
        }

        // =====================================
        // SYSTEM BAR PADDING
        // =====================================

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.homelayout),
                (v, insets) -> {

                    Insets systemBars =
                            insets.getInsets(
                                    WindowInsetsCompat.Type
                                            .systemBars()
                            );

                    v.setPadding(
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
    // REFRESH DAILY QUEST ON RETURN
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        // This runs when returning home
        // after the workout is completed.
        if (dashboardAdapter != null) {

            dashboardAdapter.notifyItemChanged(0);
        }
    }
}
