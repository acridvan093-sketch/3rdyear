package com.ridvan.fitx;

public final class LeaderboardEntry {

    public final String userId;
    public final String username;
    public final String avatarId;

    public final int weeklyTrophyPoints;
    public final long level;

    public final int rank;
    public final boolean currentUser;

    public LeaderboardEntry(
            String userId,
            String username,
            String avatarId,
            int weeklyTrophyPoints,
            long level,
            int rank,
            boolean currentUser) {

        this.userId = userId;
        this.username = username;
        this.avatarId = avatarId;

        this.weeklyTrophyPoints =
                Math.max(0, weeklyTrophyPoints);

        this.level =
                Math.max(1L, level);

        this.rank = rank;
        this.currentUser = currentUser;
    }

    public String getTrophyLabel() {

        return TrophyManager.getTrophyLabel(
                weeklyTrophyPoints
        );
    }

    public LeaderboardEntry withRank(int newRank) {

        return new LeaderboardEntry(
                userId,
                username,
                avatarId,
                weeklyTrophyPoints,
                level,
                newRank,
                currentUser
        );
    }
}