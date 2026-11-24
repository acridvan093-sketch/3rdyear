
package com.ridvan.fitx;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class AvatarSelectionActivity
        extends AppCompatActivity {

    private static final String STATE_SELECTED_AVATAR =
            "selected_avatar";

    private static final int COLUMNS = 4;

    private ImageView avatarPreview;
    private TextView avatarName;
    private LinearLayout avatarContainer;
    private TextView saveAvatarButton;

    private String selectedAvatarId;
    private String savedAvatarId;

    private String[] avatarIds;

    private LinearLayout[] avatarCards;
    private TextView[] avatarLabels;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(
                R.layout.activity_avatar_selection
        );

        avatarPreview =
                findViewById(R.id.avatarPreview);

        avatarName =
                findViewById(R.id.selectedAvatarName);

        avatarContainer =
                findViewById(R.id.avatarOptionsContainer);

        saveAvatarButton =
                findViewById(R.id.saveAvatarButton);

        savedAvatarId =
                AvatarPreferences.getSelectedAvatarId(this);

        selectedAvatarId = savedAvatarId;

        if (savedInstanceState != null) {

            String restoredAvatar =
                    savedInstanceState.getString(
                            STATE_SELECTED_AVATAR
                    );

            if (AvatarPreferences.isValidAvatar(
                    restoredAvatar)) {

                selectedAvatarId = restoredAvatar;
            }
        }

        findViewById(R.id.avatarSelectionBack)
                .setOnClickListener(view -> finish());

        saveAvatarButton.setOnClickListener(
                view -> saveAvatar()
        );

        createAvatarOptions();

        updateSelection();

        setupWindowInsets();
    }

    // =====================================
    // CREATE AVATAR GRID
    // =====================================

    private void createAvatarOptions() {

        avatarIds = AvatarPreferences.getAvatarIds();

        avatarCards =
                new LinearLayout[avatarIds.length];

        avatarLabels =
                new TextView[avatarIds.length];

        avatarContainer.removeAllViews();

        for (int start = 0;
             start < avatarIds.length;
             start += COLUMNS) {

            LinearLayout row = new LinearLayout(this);

            row.setOrientation(LinearLayout.HORIZONTAL);

            row.setGravity(Gravity.CENTER);

            row.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                    )
            );

            for (int column = 0;
                 column < COLUMNS;
                 column++) {

                int index = start + column;

                if (index >= avatarIds.length) {
                    break;
                }

                row.addView(createAvatarCard(index));
            }

            avatarContainer.addView(row);
        }
    }

    // =====================================
    // INDIVIDUAL AVATAR CARD
    // =====================================

    private LinearLayout createAvatarCard(int index) {

        String avatarId = avatarIds[index];

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.VERTICAL);

        card.setGravity(Gravity.CENTER);

        card.setPadding(
                dp(5),
                dp(10),
                dp(5),
                dp(10)
        );

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                );

        cardParams.setMargins(
                dp(4),
                dp(4),
                dp(4),
                dp(4)
        );

        card.setLayoutParams(cardParams);

        ImageView image = new ImageView(this);

        image.setLayoutParams(
                new LinearLayout.LayoutParams(
                        dp(48),
                        dp(48)
                )
        );

        image.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );

        image.setImageTintList(null);

        image.setImageResource(
                AvatarPreferences.getDrawableResId(
                        avatarId
                )
        );

        image.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO
        );

        TextView label = new TextView(this);

        label.setText(
                AvatarPreferences.getAvatarName(
                        avatarId
                )
        );

        label.setTextSize(11);

        label.setGravity(Gravity.CENTER);

        label.setTypeface(
                Typeface.DEFAULT,
                Typeface.BOLD
        );

        label.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO
        );

        LinearLayout.LayoutParams labelParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        labelParams.topMargin = dp(8);

        label.setLayoutParams(labelParams);

        card.addView(image);
        card.addView(label);

        card.setClickable(true);
        card.setFocusable(true);

        card.setOnClickListener(view -> {

            selectedAvatarId = avatarId;

            updateSelection();
        });

        avatarCards[index] = card;
        avatarLabels[index] = label;

        return card;
    }

    // =====================================
    // UPDATE SELECTED AVATAR
    // =====================================

    private void updateSelection() {

        int green = ContextCompat.getColor(
                this,
                R.color.fitx_green
        );

        int secondary = ContextCompat.getColor(
                this,
                R.color.fitx_text_secondary
        );

        avatarPreview.setImageTintList(null);

        avatarPreview.setImageResource(
                AvatarPreferences.getDrawableResId(
                        selectedAvatarId
                )
        );

        avatarName.setText(
                AvatarPreferences.getAvatarName(
                        selectedAvatarId
                )
        );

        avatarPreview.setContentDescription(
                "Preview of " +
                        AvatarPreferences.getAvatarName(
                                selectedAvatarId
                        )
        );

        for (int i = 0; i < avatarIds.length; i++) {

            boolean selected =
                    avatarIds[i].equals(selectedAvatarId);

            avatarCards[i].setBackground(
                    createCardBackground(selected)
            );

            avatarCards[i].setSelected(selected);

            avatarLabels[i].setTextColor(
                    selected ? green : secondary
            );

            avatarCards[i].setContentDescription(
                    AvatarPreferences.getAvatarName(
                            avatarIds[i]
                    ) + (selected ? ", selected" : "")
            );
        }

        boolean changed =
                !selectedAvatarId.equals(savedAvatarId);

        saveAvatarButton.setEnabled(changed);

        saveAvatarButton.setAlpha(
                changed ? 1f : 0.55f
        );

        saveAvatarButton.setText(
                changed
                        ? "Save Avatar"
                        : "Avatar Selected"
        );
    }

    // =====================================
    // DESIGN 3 CARD BACKGROUND
    // =====================================

    private GradientDrawable createCardBackground(
            boolean selected) {

        GradientDrawable background =
                new GradientDrawable();

        background.setColor(
                selected
                        ? Color.parseColor("#304A39")
                        : Color.parseColor("#252C28")
        );

        background.setCornerRadius(dp(16));

        background.setStroke(
                dp(selected ? 2 : 1),
                selected
                        ? ContextCompat.getColor(
                        this,
                        R.color.fitx_green
                )
                        : Color.parseColor("#405348")
        );

        return background;
    }

    // =====================================
    // SAVE PUBLIC AVATAR
    // =====================================

    private void saveAvatar() {

        boolean saved =
                AvatarPreferences.setSelectedAvatarId(
                        this,
                        selectedAvatarId
                );

        if (!saved) {

            Toast.makeText(
                    this,
                    "Invalid avatar selection",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        savedAvatarId = selectedAvatarId;

        setResult(RESULT_OK);

        Toast.makeText(
                this,
                "Leaderboard avatar updated",
                Toast.LENGTH_SHORT
        ).show();

        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {

        outState.putString(
                STATE_SELECTED_AVATAR,
                selectedAvatarId
        );

        super.onSaveInstanceState(outState);
    }

    private int dp(float value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.avatarSelectionRoot),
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
