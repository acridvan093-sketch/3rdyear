package com.ridvan.fitx;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class LeaderboardAdapter
        extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_PODIUM = 0;
    private static final int TYPE_RANKING = 1;

    private static final String OWN_PODIUM_TAG =
            "current_user_podium";

    private final List<LeaderboardEntry> entries =
            new ArrayList<>();

    // =====================================
    // DATA
    // =====================================

    public void submitEntries(
            List<LeaderboardEntry> newEntries) {

        entries.clear();
        entries.addAll(newEntries);

        notifyDataSetChanged();
    }

    private int getPodiumCount() {

        return Math.min(3, entries.size());
    }

    @Override
    public int getItemCount() {

        if (entries.isEmpty()) {
            return 0;
        }

        return 1 + entries.size() - getPodiumCount();
    }

    @Override
    public int getItemViewType(int position) {

        return position == 0
                ? TYPE_PODIUM
                : TYPE_RANKING;
    }

    // =====================================
    // VIEW HOLDERS
    // =====================================

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        if (viewType == TYPE_PODIUM) {

            LinearLayout podium =
                    new LinearLayout(parent.getContext());

            podium.setOrientation(
                    LinearLayout.HORIZONTAL
            );

            podium.setGravity(Gravity.BOTTOM);

            RecyclerView.LayoutParams params =
                    new RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );

            params.bottomMargin =
                    dp(parent.getContext(), 18);

            podium.setLayoutParams(params);

            return new PodiumHolder(podium);
        }

        View row =
                LayoutInflater.from(parent.getContext())
                        .inflate(
                                R.layout.item_leaderboard,
                                parent,
                                false
                        );

        return new RankingHolder(row);
    }

    @Override
    public void onBindViewHolder(
            @NonNull RecyclerView.ViewHolder holder,
            int position) {

        if (holder instanceof PodiumHolder) {

            bindPodium(
                    ((PodiumHolder) holder).container
            );

        } else {

            int entryIndex =
                    getPodiumCount() + position - 1;

            bindRankingRow(
                    holder.itemView,
                    entries.get(entryIndex)
            );
        }
    }

    // =====================================
    // TOP THREE PODIUM
    // =====================================

    private void bindPodium(LinearLayout container) {

        container.removeAllViews();

        int[] displayOrder = {1, 0, 2};

        for (int index : displayOrder) {

            if (index < getPodiumCount()) {

                container.addView(
                        createPodiumCard(
                                container.getContext(),
                                entries.get(index)
                        )
                );

            } else {

                View empty =
                        new View(container.getContext());

                container.addView(
                        empty,
                        new LinearLayout.LayoutParams(
                                0,
                                1,
                                1f
                        )
                );
            }
        }
    }

    private View createPodiumCard(
            Context context,
            LeaderboardEntry entry) {

        boolean first = entry.rank == 1;

        int rankColor = getRankColor(entry.rank);

        LinearLayout card = new LinearLayout(context);

        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        card.setPadding(
                dp(context, 6),
                dp(context, 12),
                dp(context, 6),
                dp(context, 14)
        );
        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                );

        cardParams.setMargins(
                dp(context, 3),
                0,
                dp(context, 3),
                0
        );

        card.setLayoutParams(cardParams);

        card.setBackground(
                createCardBackground(
                        context,
                        entry.currentUser,
                        rankColor
                )
        );

        if (entry.currentUser) {

            card.setTag(OWN_PODIUM_TAG);
        }

        // =====================================
        // AVATAR
        // =====================================

        int avatarSize = dp(
                context,
                first ? 72 : 58
        );

        ImageView avatar = new ImageView(context);

        avatar.setLayoutParams(
                new LinearLayout.LayoutParams(
                        avatarSize,
                        avatarSize
                )
        );

        avatar.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );

        avatar.setImageResource(
                AvatarPreferences.getDrawableResId(
                        entry.avatarId
                )
        );

        card.addView(avatar);

        // =====================================
        // RANK BADGE
        // =====================================

        TextView badge = new TextView(context);

        badge.setText(String.valueOf(entry.rank));

        badge.setTextSize(13);

        badge.setTypeface(null, Typeface.BOLD);

        badge.setTextColor(
                Color.parseColor("#0C0F0E")
        );

        badge.setGravity(Gravity.CENTER);

        GradientDrawable badgeBackground =
                new GradientDrawable();

        badgeBackground.setShape(
                GradientDrawable.OVAL
        );

        badgeBackground.setColor(rankColor);

        badge.setBackground(badgeBackground);

        LinearLayout.LayoutParams badgeParams =
                new LinearLayout.LayoutParams(
                        dp(context, 25),
                        dp(context, 25)
                );

        badgeParams.topMargin = dp(context, 4);

        card.addView(badge, badgeParams);

        // =====================================
        // USERNAME
        // =====================================

        TextView username = new TextView(context);

        username.setText(entry.username);

        username.setSingleLine(true);

        username.setEllipsize(
                TextUtils.TruncateAt.END
        );

        username.setTextSize(13);

        username.setTypeface(null, Typeface.BOLD);

        username.setGravity(Gravity.CENTER);

        username.setTextColor(
                ContextCompat.getColor(
                        context,
                        R.color.fitx_text_primary
                )
        );

        LinearLayout.LayoutParams nameParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        nameParams.topMargin = dp(context, 8);

        card.addView(username, nameParams);

        // =====================================
        // LIFETIME LEVEL
        // =====================================

        TextView level = new TextView(context);

        level.setText("Level " + entry.level);

        level.setTextSize(12);

        level.setGravity(Gravity.CENTER);

        level.setSingleLine(true);

        level.setEllipsize(
                TextUtils.TruncateAt.END
        );

        level.setTextColor(
                ContextCompat.getColor(
                        context,
                        R.color.fitx_text_secondary
                )
        );

        LinearLayout.LayoutParams levelParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        levelParams.topMargin = dp(context, 4);

        card.addView(level, levelParams);

        // =====================================
        // WEEKLY TROPHIES
        // =====================================

        LinearLayout trophyRow =
                new LinearLayout(context);

        trophyRow.setOrientation(
                LinearLayout.HORIZONTAL
        );

        trophyRow.setGravity(Gravity.CENTER);

        ImageView trophyIcon =
                new ImageView(context);

        trophyIcon.setImageResource(
                R.drawable.ic_fitx_leaderboard
        );

        trophyIcon.setColorFilter(
                ContextCompat.getColor(
                        context,
                        R.color.fitx_green
                )
        );

        trophyIcon.setContentDescription(null);

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(
                        dp(context, 17),
                        dp(context, 17)
                );

        iconParams.setMarginEnd(dp(context, 4));

        trophyRow.addView(
                trophyIcon,
                iconParams
        );

        TextView trophies = new TextView(context);

        trophies.setText(
                TrophyManager.formatTrophies(
                        entry.weeklyTrophyPoints
                )
        );

        trophies.setTextColor(
                ContextCompat.getColor(
                        context,
                        R.color.fitx_green
                )
        );

        trophies.setTypeface(
                null,
                Typeface.BOLD
        );

        trophies.setTextSize(16);

        trophyRow.addView(trophies);

        LinearLayout.LayoutParams trophyParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        trophyParams.topMargin = dp(context, 5);

        card.addView(trophyRow, trophyParams);

        // =====================================
        // CURRENT USER INDICATOR
        // =====================================

        if (entry.currentUser) {

            TextView you = new TextView(context);

            you.setText("You");

            you.setTextSize(12);

            you.setGravity(Gravity.CENTER);

            you.setTextColor(
                    ContextCompat.getColor(
                            context,
                            R.color.fitx_green
                    )
            );

            card.addView(you);
        }

        card.setContentDescription(
                "Rank " + entry.rank
                        + ", " + entry.username
                        + ", Level " + entry.level
                        + ", " + entry.getTrophyLabel()
                        + (entry.currentUser ? ", You" : "")
        );

        return card;
    }

    // =====================================
    // NORMAL AND FLOATING RANKING ROW
    // =====================================

    public static void bindRankingRow(
            View row,
            LeaderboardEntry entry) {

        Context context = row.getContext();

        TextView rank =
                row.findViewById(R.id.rankingNumber);

        ImageView avatar =
                row.findViewById(R.id.rankingAvatar);

        TextView username =
                row.findViewById(R.id.rankingUsername);

        TextView level =
                row.findViewById(R.id.rankingLevel);

        TextView trophies =
                row.findViewById(R.id.rankingTrophies);

        // Rank.

        rank.setText(
                String.valueOf(entry.rank)
        );

        // Avatar.

        avatar.setImageTintList(null);

        avatar.setImageResource(
                AvatarPreferences.getDrawableResId(
                        entry.avatarId
                )
        );

        // Username.

        username.setText(entry.username);

        // Lifetime level.

        level.setText(
                "Level " + entry.level
                        + (entry.currentUser
                        ? " • You"
                        : "")
        );

        level.setTextColor(
                ContextCompat.getColor(
                        context,
                        entry.currentUser
                                ? R.color.fitx_green
                                : R.color.fitx_text_secondary
                )
        );

        // Weekly trophies.

        trophies.setText(
                TrophyManager.formatTrophies(
                        entry.weeklyTrophyPoints
                )
        );

        trophies.setContentDescription(
                entry.getTrophyLabel()
        );

        // Rank color.

        rank.setTextColor(
                entry.rank <= 3
                        ? getRankColor(entry.rank)
                        : ContextCompat.getColor(
                        context,
                        R.color.fitx_text_secondary
                )
        );

        // Highlight current user.

        if (entry.currentUser) {

            row.setBackground(
                    createCardBackground(
                            context,
                            true,
                            ContextCompat.getColor(
                                    context,
                                    R.color.fitx_green
                            )
                    )
            );

        } else {

            row.setBackgroundResource(
                    R.drawable.bg_fitx_glass_card
            );
        }
    }

    // =====================================
    // FIND CURRENT USER'S INLINE VIEW
    // =====================================

    public View findCurrentUserView(
            RecyclerView recyclerView) {

        for (int i = 0; i < entries.size(); i++) {

            LeaderboardEntry entry = entries.get(i);

            if (!entry.currentUser) {
                continue;
            }

            RecyclerView.LayoutManager manager =
                    recyclerView.getLayoutManager();

            if (manager == null) {
                return null;
            }

            if (i < getPodiumCount()) {

                View podium =
                        manager.findViewByPosition(0);

                return podium == null
                        ? null
                        : podium.findViewWithTag(
                        OWN_PODIUM_TAG
                );
            }

            int adapterPosition =
                    i - getPodiumCount() + 1;

            return manager.findViewByPosition(
                    adapterPosition
            );
        }

        return null;
    }

    // =====================================
    //DESIGN 4 STYLING
    // =====================================
    private static android.graphics.drawable.Drawable
    createCardBackground(
            Context context,
            boolean own,
            int borderColor) {

        if (own) {

            return ContextCompat.getDrawable(
                    context,
                    R.drawable.bg_design4_glass_selected
            );
        }

        GradientDrawable drawable =
                new GradientDrawable(

                        GradientDrawable.Orientation.TL_BR,

                        new int[]{
                                Color.parseColor("#34383C"),
                                Color.parseColor("#111315"),
                                Color.parseColor("#08090B")
                        }
                );

        drawable.setCornerRadius(
                dp(context, 24)
        );

        drawable.setStroke(
                dp(context, 1),
                borderColor
        );

        return drawable;
    }

    private static int getRankColor(int rank) {

        if (rank == 1) {
            return Color.parseColor("#E8C56C");
        }

        if (rank == 2) {
            return Color.parseColor("#C0C7CE");
        }

        if (rank == 3) {
            return Color.parseColor("#C38D68");
        }

        return Color.parseColor("#B8BDC3");
    }

    private static int dp(
            Context context,
            float value) {

        return Math.round(
                value * context.getResources()
                        .getDisplayMetrics().density
        );
    }

    // =====================================
    // HOLDERS
    // =====================================

    private static class PodiumHolder
            extends RecyclerView.ViewHolder {

        final LinearLayout container;

        PodiumHolder(LinearLayout container) {

            super(container);

            this.container = container;
        }
    }

    private static class RankingHolder
            extends RecyclerView.ViewHolder {

        RankingHolder(View itemView) {

            super(itemView);
        }
    }
}