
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
                dp(context, 3),
                dp(context, 10),
                dp(context, 3),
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

        // Larger avatar for first place.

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

        // Gold, silver or bronze rank badge.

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

        // Username.

        TextView username = new TextView(context);

        username.setText(entry.username);

        username.setSingleLine(true);
        username.setEllipsize(TextUtils.TruncateAt.END);
        username.setTextSize(12);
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

        // Weekly XP.

        TextView xp = new TextView(context);

        xp.setText(entry.weeklyXp + " XP");

        xp.setTextColor(
                ContextCompat.getColor(
                        context,
                        R.color.fitx_green
                )
        );

        xp.setTypeface(null, Typeface.BOLD);
        xp.setTextSize(13);
        xp.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams xpParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        xpParams.topMargin = dp(context, 5);

        card.addView(xp, xpParams);

        if (entry.currentUser) {

            TextView you = new TextView(context);

            you.setText("You");
            you.setTextSize(11);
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
                        + ", " + entry.weeklyXp + " XP"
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

        TextView xp =
                row.findViewById(R.id.rankingXp);

        TextView you =
                row.findViewById(R.id.rankingYouLabel);

        rank.setText(
                String.valueOf(entry.rank)
        );

        avatar.setImageTintList(null);

        avatar.setImageResource(
                AvatarPreferences.getDrawableResId(
                        entry.avatarId
                )
        );

        username.setText(entry.username);

        xp.setText(entry.weeklyXp + " XP");

        you.setVisibility(
                entry.currentUser
                        ? View.VISIBLE
                        : View.GONE
        );

        rank.setTextColor(
                entry.rank <= 3
                        ? getRankColor(entry.rank)
                        : ContextCompat.getColor(
                        context,
                        R.color.fitx_text_secondary
                )
        );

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
                    R.drawable.bg_fitx_settings_card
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
    // DESIGN 3 STYLING
    // =====================================

    private static GradientDrawable createCardBackground(
            Context context,
            boolean own,
            int borderColor) {

        GradientDrawable drawable =
                new GradientDrawable();

        drawable.setColor(
                own
                        ? Color.parseColor("#263A2E")
                        : ContextCompat.getColor(
                        context,
                        R.color.fitx_card
                )
        );

        drawable.setCornerRadius(
                dp(context, 18)
        );

        drawable.setStroke(
                dp(context, own ? 2 : 1),
                own
                        ? ContextCompat.getColor(
                        context,
                        R.color.fitx_green
                )
                        : borderColor
        );

        return drawable;
    }

    private static int getRankColor(int rank) {

        if (rank == 1) {
            return Color.parseColor("#FFD166");
        }

        if (rank == 2) {
            return Color.parseColor("#C9D1D9");
        }

        if (rank == 3) {
            return Color.parseColor("#CD8B54");
        }

        return Color.parseColor("#ADB5B0");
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
