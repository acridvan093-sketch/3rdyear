
package com.ridvan.fitx;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import android.content.Intent;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class NotificationCenterActivity
        extends AppCompatActivity {

    private LinearLayout notificationsList;
    private View emptyState;
    private View historyScroll;

    private TextView clearHistoryButton;
    private TextView notificationCount;
    private String notificationUserUid;
    private boolean isCurrentNotificationUser() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && notificationUserUid != null
                && notificationUserUid.equals(user.getUid());
    }

    private void returnToAuthentication() {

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            returnToAuthentication();

            return;
        }

        notificationUserUid = user.getUid();

        String reminderOwnerUid =
                getIntent().getStringExtra(
                        DailyReminderScheduler.EXTRA_USER_UID
                );

        if (reminderOwnerUid != null
                && !notificationUserUid.equals(reminderOwnerUid)) {

            finish();

            return;
        }

        if (!OnboardingPreferences.isCompleted(this)) {

            returnToAuthentication();

            return;
        }

        EdgeToEdge.enable(this);

        setContentView(
                R.layout.activity_notification_center
        );

        notificationsList =
                findViewById(R.id.notificationsList);

        emptyState =
                findViewById(R.id.notificationsEmptyState);

        historyScroll =
                findViewById(R.id.notificationHistoryScroll);

        clearHistoryButton =
                findViewById(R.id.clearNotificationHistory);

        notificationCount =
                findViewById(R.id.notificationCount);

        findViewById(R.id.notificationsBackButton)
                .setOnClickListener(view -> finish());

        clearHistoryButton.setOnClickListener(
                view -> confirmClearHistory()
        );

        setupWindowInsets();
    }

    @Override
    protected void onResume() {

        super.onResume();

        if (isFinishing() || isDestroyed()) {

            return;
        }

        if (!isCurrentNotificationUser()) {

            returnToAuthentication();

            return;
        }

        renderNotifications();

        FitXNotificationStore.markAllRead(this);
    }

    // =====================================
    // DISPLAY NOTIFICATIONS
    // =====================================

    private void renderNotifications() {

        List<FitXNotificationStore.Item> items =
                FitXNotificationStore.getAll(this);

        notificationsList.removeAllViews();

        boolean hasItems = !items.isEmpty();

        emptyState.setVisibility(
                hasItems ? View.GONE : View.VISIBLE
        );

        historyScroll.setVisibility(
                hasItems ? View.VISIBLE : View.GONE
        );

        clearHistoryButton.setVisibility(
                hasItems ? View.VISIBLE : View.GONE
        );

        if (!hasItems) {

            notificationCount.setText(
                    "Your workout reminders will appear here"
            );

            return;
        }

        notificationCount.setText(
                items.size() == 1
                        ? "1 delivered reminder"
                        : items.size() + " delivered reminders"
        );

        for (FitXNotificationStore.Item item : items) {

            notificationsList.addView(
                    createNotificationCard(item)
            );
        }
    }

    // =====================================
    // DESIGN 3 NOTIFICATION CARDS
    // =====================================

    private View createNotificationCard(
            FitXNotificationStore.Item item) {

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.VERTICAL);

        card.setPadding(
                dp(18),
                dp(16),
                dp(18),
                dp(16)
        );

        card.setBackgroundResource(
                R.drawable.bg_fitx_settings_card
        );

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(12);

        card.setLayoutParams(cardParams);

        LinearLayout titleRow =
                new LinearLayout(this);

        titleRow.setOrientation(
                LinearLayout.HORIZONTAL
        );

        titleRow.setGravity(
                Gravity.CENTER_VERTICAL
        );

        TextView title = new TextView(this);

        title.setText(item.title);
        title.setTextSize(16);

        title.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        title.setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_primary
                )
        );

        title.setLayoutParams(
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                )
        );

        titleRow.addView(title);

        // NEW indicator for unread reminders.

        if (!item.read) {

            TextView unread = new TextView(this);

            unread.setText("NEW");
            unread.setTextSize(11);

            unread.setTypeface(
                    null,
                    android.graphics.Typeface.BOLD
            );

            unread.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_green
                    )
            );

            unread.setPadding(
                    dp(10), 0, 0, 0
            );

            titleRow.addView(unread);
        }

        card.addView(titleRow);

        // Reminder message.

        TextView message = new TextView(this);

        message.setText(item.message);
        message.setTextSize(14);

        message.setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_secondary
                )
        );

        LinearLayout.LayoutParams messageParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        messageParams.topMargin = dp(8);

        card.addView(
                message,
                messageParams
        );

        // Delivered date and time.

        TextView time = new TextView(this);

        time.setText(
                DateFormat.getDateTimeInstance(
                        DateFormat.MEDIUM,
                        DateFormat.SHORT
                ).format(
                        new Date(item.deliveredAt)
                )
        );

        time.setTextSize(12);

        time.setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_secondary
                )
        );

        LinearLayout.LayoutParams timeParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        timeParams.topMargin = dp(10);

        card.addView(
                time,
                timeParams
        );

        return card;
    }

    // =====================================
    // CLEAR NOTIFICATION HISTORY
    // =====================================

    private void confirmClearHistory() {
        if (!isCurrentNotificationUser()) {

            returnToAuthentication();

            return;
        }
        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle(
                                "Clear Notification History?"
                        )
                        .setMessage(
                                "This removes delivered reminders "
                                        + "from the FitX Notification Center. "
                                        + "Your future scheduled reminders "
                                        + "will not be affected."
                        )
                        .setNegativeButton(
                                "Cancel",
                                null
                        )
                        .setPositiveButton(
                                "Clear History",
                                (d, which) -> {

                                    if (!isCurrentNotificationUser()) {

                                        returnToAuthentication();

                                        return;
                                    }

                                    FitXNotificationStore.clearHistory(this);

                                    renderNotifications();
                                }
                        )
                        .create();

        dialog.setOnShowListener(ignored -> {

            int green = ContextCompat.getColor(
                    this,
                    R.color.fitx_green
            );

            if (dialog.getButton(
                    AlertDialog.BUTTON_NEGATIVE
            ) != null) {

                dialog.getButton(
                        AlertDialog.BUTTON_NEGATIVE
                ).setTextColor(green);
            }

            if (dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ) != null) {

                dialog.getButton(
                        AlertDialog.BUTTON_POSITIVE
                ).setTextColor(green);
            }
        });

        dialog.show();
    }

    // =====================================
    // DP HELPER
    // =====================================

    private int dp(int value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics().density
        );
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.notificationsRoot),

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
