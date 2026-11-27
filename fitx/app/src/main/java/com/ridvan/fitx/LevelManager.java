package com.ridvan.fitx;

public final class LevelManager {


    private static final int FIRST_LEVEL_XP = 100;
    private static final int SECOND_LEVEL_XP = 133;

    private static final int GROWTH_PERCENT = 10;
    private static final int MAX_XP_PER_LEVEL = 300;

    private LevelManager() {
    }

    // =====================================
    // XP REQUIREMENT GROWTH
    // =====================================

    private static int nextRequirement(
            long level,
            int current) {

        if (level == 1) {
            return SECOND_LEVEL_XP;
        }

        int increased =
                (current * (100 + GROWTH_PERCENT) + 50)
                        / 100;

        return Math.min(
                MAX_XP_PER_LEVEL,
                increased
        );
    }

    // =====================================
    // XP REQUIRED FOR A SPECIFIC LEVEL
    // =====================================

    public static int getXpRequiredForLevel(long level) {

        if (level < 1) {

            throw new IllegalArgumentException(
                    "Level must be at least 1"
            );
        }

        int required = FIRST_LEVEL_XP;

        for (long current = 1;
             current < level
                     && required < MAX_XP_PER_LEVEL;
             current++) {

            required = nextRequirement(
                    current,
                    required
            );
        }

        return required;
    }

    // =====================================
    // CALCULATE LEVEL AND XP PROGRESS
    // =====================================

    public static LevelProgress calculate(long totalXp) {

        long remaining = Math.max(0L, totalXp);

        long level = 1;

        int required = FIRST_LEVEL_XP;

        // Calculate increasing XP requirements.

        while (required < MAX_XP_PER_LEVEL
                && remaining >= required) {

            remaining -= required;

            required = nextRequirement(
                    level,
                    required
            );

            level++;
        }

        // Continue unlimited level progression
        // after reaching the XP requirement ceiling.

        if (required == MAX_XP_PER_LEVEL) {

            level += remaining / required;

            remaining %= required;
        }

        return new LevelProgress(
                level,
                (int) remaining,
                required,
                getTitleForLevel(level)
        );
    }

    // =====================================
    // TITLE PROGRESSION
    // =====================================

    public static String getTitleForLevel(long level) {

        if (level < 10) {
            return "Fitness Rookie";
        }

        if (level < 20) {
            return "Habit Builder";
        }

        if (level < 30) {
            return "Dedicated";
        }

        if (level < 40) {
            return "Veteran";
        }

        if (level < 50) {
            return "Champion";
        }

        // Continue Legend ranks indefinitely.

        return "Legend " + (level / 10 - 4);
    }

    // =====================================
    // LEVEL PROGRESS DATA MODEL
    // =====================================

    public static final class LevelProgress {

        public final long level;

        public final int xpIntoLevel;

        public final int xpRequired;

        public final String title;

        private LevelProgress(
                long level,
                int xpIntoLevel,
                int xpRequired,
                String title) {

            this.level = level;

            this.xpIntoLevel = xpIntoLevel;

            this.xpRequired = xpRequired;

            this.title = title;
        }
    }
}