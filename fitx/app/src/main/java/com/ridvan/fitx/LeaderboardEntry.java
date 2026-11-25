
package com.ridvan.fitx;

public final class LeaderboardEntry {

    public final String userId;
    public final String username;
    public final String avatarId;

    public final int weeklyXp;
    public final int rank;

    public final boolean currentUser;

    public LeaderboardEntry(
            String userId,
            String username,
            String avatarId,
            int weeklyXp,
            int rank,
            boolean currentUser) {

        this.userId = userId;
        this.username = username;
        this.avatarId = avatarId;

        this.weeklyXp = Math.max(0, weeklyXp);
        this.rank = rank;

        this.currentUser = currentUser;
    }

    public LeaderboardEntry withRank(int newRank) {

        return new LeaderboardEntry(
                userId,
                username,
                avatarId,
                weeklyXp,
                newRank,
                currentUser
        );
    }
}
