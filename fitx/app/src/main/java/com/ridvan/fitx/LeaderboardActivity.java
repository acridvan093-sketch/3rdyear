package com.ridvan.fitx;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class LeaderboardActivity
        extends AppCompatActivity {

    // =====================================
    // NAVIGATION
    // =====================================

    public static final String EXTRA_DESTINATION =
            "leaderboard_destination";

    public static final String DESTINATION_HOME =
            "home";

    public static final String DESTINATION_SETTINGS =
            "settings";

    // =====================================
    // VIEWS
    // =====================================

    private View onlinePanel;
    private View offlinePanel;
    private View pinnedRanking;

    private TextView networkStatus;
    private TextView weekLabel;
    private TextView usernameNotice;

    private RecyclerView recyclerView;
    private LeaderboardAdapter adapter;

    private LeaderboardEntry currentUserEntry;

    // =====================================
    // NETWORK AND REFRESH STATE
    // =====================================

    private boolean activityStarted = false;

    private ConnectivityManager registeredManager;

    private String lastSnapshot = null;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final Runnable refreshTicker =
            new Runnable() {

                @Override
                public void run() {

                    if (!activityStarted) {
                        return;
                    }

                    refreshScreen();

                    handler.postDelayed(
                            this,
                            2000L
                    );
                }
            };

    private final ConnectivityManager.NetworkCallback
            networkCallback =
            new ConnectivityManager.NetworkCallback() {

                @Override
                public void onAvailable(Network network) {

                    requestNetworkRefresh();
                }

                @Override
                public void onLost(Network network) {

                    requestNetworkRefresh();
                }

                @Override
                public void onCapabilitiesChanged(
                        Network network,
                        NetworkCapabilities capabilities) {

                    requestNetworkRefresh();
                }
            };

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        // Preserve seamless navigation transitions.

        if (Build.VERSION.SDK_INT >= 34) {

            overrideActivityTransition(
                    OVERRIDE_TRANSITION_OPEN,
                    0,
                    0
            );

            overrideActivityTransition(
                    OVERRIDE_TRANSITION_CLOSE,
                    0,
                    0
            );
        }

        EdgeToEdge.enable(this);

        setContentView(
                R.layout.activity_leaderboard
        );

        onlinePanel =
                findViewById(
                        R.id.leaderboardOnlinePanel
                );

        offlinePanel =
                findViewById(
                        R.id.leaderboardOfflinePanel
                );

        pinnedRanking =
                findViewById(
                        R.id.leaderboardPinned
                );

        networkStatus =
                findViewById(
                        R.id.leaderboardNetworkStatus
                );

        weekLabel =
                findViewById(
                        R.id.leaderboardWeekLabel
                );

        usernameNotice =
                findViewById(
                        R.id.leaderboardUsernameNotice
                );

        recyclerView =
                findViewById(
                        R.id.leaderboardRecyclerView
                );

        setupRecyclerView();
        setupNavigation();
        setupWindowInsets();

        findViewById(
                R.id.leaderboardRetryButton
        ).setOnClickListener(view -> {

            refreshScreen();

            if (!NetworkUtils.hasInternet(this)) {

                Toast.makeText(
                        this,
                        "No internet connection available",
                        Toast.LENGTH_SHORT
                ).show();
            }
        });
    }

    // =====================================
    // NAVIGATION TRANSITION
    // =====================================

    @Override
    public void finish() {

        super.finish();

        if (Build.VERSION.SDK_INT < 34) {

            overridePendingTransition(0, 0);
        }
    }

    // =====================================
    // RECYCLER VIEW
    // =====================================

    private void setupRecyclerView() {

        recyclerView.setLayoutManager(
                new LinearLayoutManager(this)
        );

        recyclerView.setItemAnimator(null);

        adapter = new LeaderboardAdapter();

        recyclerView.setAdapter(adapter);

        recyclerView.addOnScrollListener(
                new RecyclerView.OnScrollListener() {

                    @Override
                    public void onScrolled(
                            RecyclerView recycler,
                            int dx,
                            int dy) {

                        updateFloatingRanking();
                    }
                }
        );

        recyclerView.addOnLayoutChangeListener(
                (view, left, top, right, bottom,
                 oldLeft, oldTop,
                 oldRight, oldBottom) -> {

                    updateFloatingRanking();
                }
        );
    }

    // =====================================
    // START NETWORK MONITORING
    // =====================================

    @Override
    protected void onStart() {

        super.onStart();

        activityStarted = true;

        lastSnapshot = null;

        registerNetworkMonitoring();

        handler.removeCallbacks(refreshTicker);

        handler.post(refreshTicker);
    }

    private void registerNetworkMonitoring() {

        if (Build.VERSION.SDK_INT
                < Build.VERSION_CODES.N) {

            return;
        }

        if (registeredManager != null) {

            return;
        }

        ConnectivityManager manager =
                NetworkUtils.getManager(this);

        if (manager == null) {

            return;
        }

        try {

            manager.registerDefaultNetworkCallback(
                    networkCallback
            );

            registeredManager = manager;

        } catch (RuntimeException ignored) {

            // Periodic refresh remains active
            // if network registration fails.
        }
    }

    private void requestNetworkRefresh() {

        handler.post(() -> {

            if (activityStarted) {

                refreshScreen();
            }
        });
    }

    // =====================================
    // STOP NETWORK MONITORING
    // =====================================

    @Override
    protected void onStop() {

        activityStarted = false;

        handler.removeCallbacksAndMessages(null);

        if (registeredManager != null) {

            try {

                registeredManager
                        .unregisterNetworkCallback(
                                networkCallback
                        );

            } catch (IllegalArgumentException ignored) {
            }

            registeredManager = null;
        }

        super.onStop();
    }

    // =====================================
    // ONLINE / OFFLINE STATE
    // =====================================

    private void refreshScreen() {

        if (!NetworkUtils.hasInternet(this)) {

            showOffline();

            return;
        }

        showOnline();
    }

    private void showOffline() {

        onlinePanel.setVisibility(View.GONE);

        offlinePanel.setVisibility(View.VISIBLE);

        pinnedRanking.setVisibility(View.INVISIBLE);

        networkStatus.setText("Offline");

        networkStatus.setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_secondary
                )
        );

        currentUserEntry = null;

        if (lastSnapshot != null) {

            adapter.submitEntries(
                    new ArrayList<>()
            );
        }

        lastSnapshot = null;
    }

    private void showOnline() {

        offlinePanel.setVisibility(View.GONE);

        onlinePanel.setVisibility(View.VISIBLE);

        networkStatus.setText("Online");

        networkStatus.setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_green
                )
        );

        refreshRankings();
    }

    // =====================================
    // WEEKLY DATE RANGE
    // =====================================

    private Calendar getWeekStart(Calendar today) {

        Calendar monday =
                (Calendar) today.clone();

        int daysSinceMonday =
                (monday.get(Calendar.DAY_OF_WEEK)
                        + 5) % 7;

        monday.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        monday.set(Calendar.HOUR_OF_DAY, 0);
        monday.set(Calendar.MINUTE, 0);
        monday.set(Calendar.SECOND, 0);
        monday.set(Calendar.MILLISECOND, 0);

        return monday;
    }

    private void updateWeekLabel(Calendar monday) {

        Calendar sunday =
                (Calendar) monday.clone();

        sunday.add(Calendar.DAY_OF_YEAR, 6);

        SimpleDateFormat formatter =
                new SimpleDateFormat(
                        "dd MMM",
                        Locale.getDefault()
                );

        weekLabel.setText(
                formatter.format(monday.getTime())
                        + " – "
                        + formatter.format(sunday.getTime())
        );
    }

    // =====================================
    // RETRIEVE LOCAL PUBLIC PROFILE
    // =====================================

    private String getSavedUsername() {

        SharedPreferences preferences =
                getSharedPreferences(
                        "fitx_profile",
                        MODE_PRIVATE
                );

        return preferences.getString(
                "username",
                "Athlete"
        );
    }

    // =====================================
    // REFRESH WEEKLY TROPHY RANKINGS
    // =====================================

    private void refreshRankings() {

        Calendar today =
                Calendar.getInstance();

        Calendar monday =
                getWeekStart(today);

        String username =
                getSavedUsername();

        String avatarId =
                AvatarPreferences.getSelectedAvatarId(
                        this
                );

        // Retrieve the current week's trophy points.

        int weeklyTrophyPoints =
                TrophyManager.getWeeklyTrophyPoints(
                        this,
                        today
                );

        // Retrieve the current lifetime level.

        long level =
                LevelManager.calculate(
                        DailyQuestProgress.getTotalXp(this)
                ).level;

        String dateKey =
                new SimpleDateFormat(
                        "yyyy-MM-dd",
                        Locale.US
                ).format(today.getTime());

        String snapshot =
                dateKey + "|"
                        + username + "|"
                        + avatarId + "|"
                        + weeklyTrophyPoints + "|"
                        + level;

        // Avoid rebuilding the list every two seconds
        // unless something has actually changed.

        if (snapshot.equals(lastSnapshot)) {

            updateFloatingRanking();

            return;
        }

        lastSnapshot = snapshot;

        updateWeekLabel(monday);

        boolean validUsername =
                UsernameValidator.isValid(username);

        usernameNotice.setVisibility(
                validUsername
                        ? View.GONE
                        : View.VISIBLE
        );

        int daysThisWeek =
                (today.get(Calendar.DAY_OF_WEEK)
                        + 5) % 7 + 1;

        // =====================================
        // DEMO DATA
        // =====================================

        List<LeaderboardEntry> entries =
                createDemoEntries(daysThisWeek);

        // Add the actual local user.

        if (validUsername) {

            entries.add(
                    new LeaderboardEntry(
                            "local_user",
                            username,
                            avatarId,
                            weeklyTrophyPoints,
                            level,
                            0,
                            true
                    )
            );
        }

        // =====================================
        // SORT BY WEEKLY TROPHIES
        // =====================================

        entries.sort((first, second) -> {

            int trophyComparison =
                    Integer.compare(
                            second.weeklyTrophyPoints,
                            first.weeklyTrophyPoints
                    );

            if (trophyComparison != 0) {

                return trophyComparison;
            }

            // Stable demo tie-breaker.
            // Lifetime level does not influence rank.

            return first.userId.compareTo(
                    second.userId
            );
        });

        List<LeaderboardEntry> rankedEntries =
                new ArrayList<>();

        currentUserEntry = null;

        for (int i = 0; i < entries.size(); i++) {

            LeaderboardEntry rankedEntry =
                    entries.get(i).withRank(i + 1);

            rankedEntries.add(rankedEntry);

            if (rankedEntry.currentUser) {

                currentUserEntry = rankedEntry;
            }
        }

        // =====================================
        // FLOATING PERSONAL RANKING
        // =====================================

        pinnedRanking.setVisibility(View.INVISIBLE);

        if (currentUserEntry != null) {

            LeaderboardAdapter.bindRankingRow(
                    pinnedRanking,
                    currentUserEntry
            );

            // Reserve space for the floating row.

            recyclerView.setPadding(
                    0,
                    0,
                    0,
                    dp(88)
            );

        } else {

            recyclerView.setPadding(
                    0,
                    0,
                    0,
                    0
            );
        }

        adapter.submitEntries(rankedEntries);

        recyclerView.post(
                this::updateFloatingRanking
        );
    }

    // =====================================
    // FICTIONAL DEMO RANKINGS
    // =====================================

    private List<LeaderboardEntry> createDemoEntries(
            int daysThisWeek) {

        String[] names = {

                "IronWolf",
                "CyberRunner",
                "GreenKnight",
                "Shadow07",
                "PeakAthlete",
                "NightNinja",
                "NovaFit",
                "SteelWarrior",
                "RapidBoxer",
                "OrbitRunner",
                "Endurance99",
                "CoreChampion",
                "Velocity",
                "ZenRunner",
                "PowerPulse",
                "AlphaRunner",
                "SwiftCore",
                "TrailMaster",
                "Atlas",
                "NeonStride"
        };

        String[] avatars =
                AvatarPreferences.getAvatarIds();

        List<LeaderboardEntry> entries =
                new ArrayList<>();

        for (int i = 0; i < names.length; i++) {

            // Simulated Daily Quest completions.

            int completedDays =
                    Math.max(
                            0,
                            daysThisWeek - (i % 4)
                    );

            int onTimeDays =
                    Math.max(
                            0,
                            completedDays - (i % 3)
                    );

            int outsideDays =
                    completedDays - onTimeDays;

            // On-time quest = 2 points.
            // Outside schedule = 1 point.

            int questPoints =
                    onTimeDays *
                            TrophyManager.ON_TIME_QUEST_POINTS

                            + outsideDays *
                            TrophyManager.OUTSIDE_QUEST_POINTS;

            // Simulated Freestyle trophy days.
            // Maximum one trophy per day.

            int freestyleDays =
                    Math.max(
                            0,
                            daysThisWeek - (i % 5)
                    );

            int freestylePoints =
                    freestyleDays *
                            TrophyManager.FREESTYLE_POINTS;

            // Total weekly trophy points.

            int totalTrophyPoints =
                    questPoints + freestylePoints;

            // Fictional lifetime level.
            // Independent of the weekly trophy count.

            long demoLevel =
                    3L + ((i * 7L) % 47L);

            entries.add(
                    new LeaderboardEntry(
                            String.format(
                                    Locale.US,
                                    "demo_%02d",
                                    i + 1
                            ),
                            names[i],
                            avatars[i % avatars.length],
                            totalTrophyPoints,
                            demoLevel,
                            0,
                            false
                    )
            );
        }

        return entries;
    }

    // =====================================
    // FLOATING PERSONAL RANKING
    // =====================================

    private void updateFloatingRanking() {

        if (!activityStarted

                || currentUserEntry == null

                || onlinePanel.getVisibility()
                != View.VISIBLE) {

            pinnedRanking.setVisibility(
                    View.INVISIBLE
            );

            return;
        }

        View inlineView =
                adapter.findCurrentUserView(
                        recyclerView
                );

        boolean inlineVisible =
                isInlineRankingVisible(inlineView);

        // Hide the floating row whenever the user's
        // natural ranking is visible.

        pinnedRanking.setVisibility(
                inlineVisible
                        ? View.INVISIBLE
                        : View.VISIBLE
        );
    }

    private boolean isInlineRankingVisible(
            View inlineView) {

        if (inlineView == null) {

            return false;
        }

        Rect listBounds = new Rect();

        if (!recyclerView.getGlobalVisibleRect(
                listBounds)) {

            return false;
        }

        listBounds.bottom -=
                recyclerView.getPaddingBottom();

        Rect rowBounds = new Rect();

        if (!inlineView.getGlobalVisibleRect(
                rowBounds)) {

            return false;
        }

        return Rect.intersects(
                listBounds,
                rowBounds
        );
    }

    // =====================================
    // BOTTOM NAVIGATION
    // =====================================

    private void setupNavigation() {

        int selected =
                ContextCompat.getColor(
                        this,
                        R.color.fitx_background
                );

        int unselected =
                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_secondary
                );

        findViewById(
                R.id.homeSelection
        ).setBackground(null);

        findViewById(
                R.id.settingsSelection
        ).setBackground(null);

        findViewById(
                R.id.leaderboardSelection
        ).setBackgroundResource(
                R.drawable.bg_nav_selected
        );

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

        homeIcon.setColorFilter(unselected);

        settingsIcon.setColorFilter(unselected);

        leaderboardIcon.setImageTintList(null);

        leaderboardIcon.setColorFilter(selected);

        homeText.setTextColor(unselected);

        settingsText.setTextColor(unselected);

        leaderboardText.setTextColor(selected);

        findViewById(R.id.navLeaderboard)
                .setSelected(true);

        findViewById(R.id.navHome)
                .setOnClickListener(view -> {

                    returnToMain(DESTINATION_HOME);
                });

        findViewById(R.id.navSettings)
                .setOnClickListener(view -> {

                    returnToMain(
                            DESTINATION_SETTINGS
                    );
                });
    }

    private void returnToMain(String destination) {

        Intent result = new Intent();

        result.putExtra(
                EXTRA_DESTINATION,
                destination
        );

        setResult(RESULT_OK, result);

        finish();
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.leaderboardRoot),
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

    private int dp(float value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }
}