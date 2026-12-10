package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Locale;

public final class WorkoutPlanManager {

    // LEVEL MILESTONES

    public static final int PUSHUP_TRANSITION_LEVEL = 10;
    public static final int ADVANCED_PLANK_LEVEL = 26;
    public static final int MAINTENANCE_LEVEL = 50;

    public static final int QUESTS_PER_INCREASE = 3;
    public static final int SET_LEVEL_INTERVAL = 7;

    // EXERCISE LIMITS

    public static final int MAX_SQUATS_PER_SET = 15;
    public static final int MAX_PUSHUPS_PER_SET = 13;

    public static final int MAX_REGULAR_PLANK_SECONDS = 30;
    public static final int MAX_ADVANCED_PLANK_SECONDS = 60;

    public static final int MAX_DAILY_SQUATS = 100;
    public static final int MAX_DAILY_PUSHUPS = 100;
    public static final int MAX_DAILY_PLANK_SECONDS = 180;

    public static final int MAX_SQUAT_SETS = 7;
    public static final int MAX_PUSHUP_SETS = 8;

    private static final String PREFS =
            "fitx_workout_plans";

    private WorkoutPlanManager() {
    }

    // =====================================
    // EXERCISE VARIATIONS
    // =====================================

    public enum Variation {

        SQUATS,
        STANDARD_PUSHUPS,
        KNEE_PUSHUPS,
        PLANK,
        ALTERNATIVE_REQUIRED
    }

    // =====================================
    // INTERNAL WORKOUT TRACKS
    // =====================================

    private enum Track {

        SQUAT_BEGINNER,
        SQUAT_UNSURE,
        SQUAT_ALTERNATIVE,
        SQUAT_DEVELOPMENT,
        SQUAT_INTERMEDIATE,

        PUSHUP_KNEE,
        PUSHUP_BEGINNER_STANDARD,
        PUSHUP_TRANSITION,
        PUSHUP_INTERMEDIATE,

        PLANK_BEGINNER,
        PLANK_UNSURE,
        PLANK_DEVELOPMENT,
        PLANK_INTERMEDIATE,
        PLANK_ADVANCED,

        MAINTENANCE_SQUAT,
        MAINTENANCE_PUSHUP,
        MAINTENANCE_PLANK
    }

    // =====================================
    // INDIVIDUAL EXERCISE PLAN
    // =====================================

    public static final class ExercisePlan {

        private final Track track;
        private final int[] targets;

        public final String exerciseId;

        public final Variation variation;

        public final int sets;
        public final int targetPerSet;
        public final int completedQuests;

        public final boolean timed;

        private ExercisePlan(
                Track track,
                int completedQuests,
                int[] targets) {

            this.track = track;

            this.completedQuests =
                    Math.max(0, completedQuests);

            this.targets = targets.clone();

            this.sets = targets.length;

            this.targetPerSet =
                    sets == 0 ? 0 : targets[0];

            switch (track) {

                case SQUAT_ALTERNATIVE:

                    exerciseId =
                            FitnessPreferences.SQUAT;

                    variation =
                            Variation.ALTERNATIVE_REQUIRED;

                    break;

                case SQUAT_BEGINNER:
                case SQUAT_UNSURE:
                case SQUAT_DEVELOPMENT:
                case SQUAT_INTERMEDIATE:
                case MAINTENANCE_SQUAT:

                    exerciseId =
                            FitnessPreferences.SQUAT;

                    variation = Variation.SQUATS;

                    break;

                case PUSHUP_KNEE:

                    exerciseId =
                            FitnessPreferences.PUSHUP;

                    variation =
                            Variation.KNEE_PUSHUPS;

                    break;

                case PUSHUP_BEGINNER_STANDARD:
                case PUSHUP_TRANSITION:
                case PUSHUP_INTERMEDIATE:
                case MAINTENANCE_PUSHUP:

                    exerciseId =
                            FitnessPreferences.PUSHUP;

                    variation =
                            Variation.STANDARD_PUSHUPS;

                    break;

                default:

                    exerciseId =
                            FitnessPreferences.PLANK;

                    variation = Variation.PLANK;

                    break;
            }

            timed = variation == Variation.PLANK;
        }

        public String getDisplayName() {

            switch (variation) {

                case SQUATS:
                    return "Squats";

                case KNEE_PUSHUPS:
                    return "Knee Push-ups";

                case STANDARD_PUSHUPS:
                    return "Push-ups";

                case PLANK:
                    return "Plank";

                default:
                    return "Squats";
            }
        }

        public boolean requiresAlternative() {

            return variation ==
                    Variation.ALTERNATIVE_REQUIRED;
        }

        public int getTarget(int setIndex) {

            if (setIndex < 0 ||
                    setIndex >= targets.length) {

                return 0;
            }

            return targets[setIndex];
        }

        public int[] getTargets() {

            return targets.clone();
        }

        public int getTotalTarget() {

            int total = 0;

            for (int target : targets) {

                total += target;
            }

            return total;
        }

        public String getTargetLabel() {

            if (requiresAlternative()) {

                return "Fitness reassessment required";
            }

            String unit =
                    timed ? " sec" : " reps";

            boolean equal = true;

            for (int target : targets) {

                if (target != targetPerSet) {

                    equal = false;

                    break;
                }
            }

            if (equal) {

                return sets

                        + (sets == 1
                        ? " set × "
                        : " sets × ")

                        + targetPerSet

                        + unit;
            }

            StringBuilder result =
                    new StringBuilder();

            result.append(sets)
                    .append(" sets: ");

            for (int i = 0;
                 i < targets.length;
                 i++) {

                if (i > 0) {

                    result.append(" + ");
                }

                result.append(targets[i]);
            }

            return result.append(unit).toString();
        }
    }

    // =====================================
    // COMPLETE DAILY WORKOUT PLAN
    // =====================================

    public static final class DailyPlan {

        public final String dateKey;

        public final long level;

        public final boolean maintenance;

        public final ExercisePlan squat;
        public final ExercisePlan pushUp;
        public final ExercisePlan plank;

        private DailyPlan(
                String dateKey,
                long level,
                boolean maintenance,
                ExercisePlan squat,
                ExercisePlan pushUp,
                ExercisePlan plank) {

            this.dateKey = dateKey;

            this.level = level;

            this.maintenance = maintenance;

            this.squat = squat;

            this.pushUp = pushUp;

            this.plank = plank;
        }

        public ExercisePlan[] getExercises() {

            return new ExercisePlan[]{
                    squat,
                    pushUp,
                    plank
            };
        }

        public boolean canStart() {

            for (ExercisePlan exercise :
                    getExercises()) {

                if (exercise.requiresAlternative()

                        || exercise.getTotalTarget() <= 0) {

                    return false;
                }
            }

            return true;
        }

        // LEGACY CALENDAR-DAY CHECK

        public boolean isToday() {

            return dateKey.equals(todayKey());
        }

        // SECURE QUEST CYCLE CHECK

        public boolean isCurrentCycle(
                Context context) {

            if (!TimeSecurityManager.canEarnRewards(
                    context
            )) {

                return false;
            }

            String currentCycleKey =
                    QuestCycleManager.getCurrentCycleKey(
                            context,
                            maintenance
                    );

            return dateKey.equals(currentCycleKey);
        }
    }

    // =====================================
    // STORAGE AND DATE HELPERS
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREFS
        );
    }

    public static String todayKey() {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(
                Calendar.getInstance().getTime()
        );
    }

    private static Calendar calendarForDate(
            String date) {

        String[] values = date.split("-");

        Calendar calendar =
                Calendar.getInstance();

        calendar.clear();

        calendar.set(
                Integer.parseInt(values[0]),
                Integer.parseInt(values[1]) - 1,
                Integer.parseInt(values[2])
        );

        return calendar;
    }

    public static long getCurrentLevel(
            Context context) {

        return LevelManager.calculate(
                DailyQuestProgress.getTotalXp(context)
        ).level;
    }

    public static boolean isMaintenanceUnlocked(
            Context context) {

        return getCurrentLevel(context)
                >= MAINTENANCE_LEVEL;
    }

    public static boolean isMaintenanceToday(
            Context context) {

        return getDailyPlan(context).maintenance;
    }

    public static String getCurrentQuestKey(
            Context context) {

        return getDailyPlan(context).dateKey;
    }

    // =====================================
    // READINESS SETTINGS
    // =====================================

    public static boolean setStandardPushupReady(
            Context context,
            boolean ready) {

        return prefs(context).edit()

                .putBoolean(
                        "standard_pushup_ready",
                        ready
                )

                .commit();
    }

    public static boolean isStandardPushupReady(
            Context context) {

        return prefs(context).getBoolean(
                "standard_pushup_ready",
                false
        );
    }

    public static boolean setAdvancedPlankReady(
            Context context,
            boolean ready) {

        return prefs(context).edit()

                .putBoolean(
                        "advanced_plank_ready",
                        ready
                )

                .commit();
    }

    public static boolean isAdvancedPlankReady(
            Context context) {

        return prefs(context).getBoolean(
                "advanced_plank_ready",
                false
        );
    }

    // =====================================
    // MAINTENANCE TARGET SETTINGS
    // =====================================

    private static int maintenanceTarget(
            Context context,
            String exerciseId,
            int maximum) {

        int saved = prefs(context).getInt(
                "maintenance_target_" + exerciseId,
                maximum
        );

        return Math.max(
                1,
                Math.min(maximum, saved)
        );
    }

    public static synchronized boolean
    setMaintenanceTargets(
            Context context,
            int squats,
            int pushups,
            int plankSeconds) {

        if (squats < 1 ||
                squats > MAX_DAILY_SQUATS ||

                pushups < 1 ||
                pushups > MAX_DAILY_PUSHUPS ||

                plankSeconds < 1 ||
                plankSeconds > MAX_DAILY_PLANK_SECONDS) {

            return false;
        }

        if (!AccountDeletionState
                .isCurrentAccountActive(context)) {

            return false;
        }

        return prefs(context).edit()

                .putInt(
                        "maintenance_target_squat",
                        squats
                )

                .putInt(
                        "maintenance_target_pushup",
                        pushups
                )

                .putInt(
                        "maintenance_target_plank",
                        plankSeconds
                )

                .commit();
    }

    // =====================================
    // SELECT SQUAT TRACK
    // =====================================

    private static Track selectSquatTrack(
            Context context,
            long level) {

        String experience =
                FitnessPreferences.getExperience(
                        context,
                        FitnessPreferences.SQUAT
                );

        String ability =
                FitnessPreferences.getAbility(
                        context,
                        FitnessPreferences.SQUAT
                );

        if (FitnessPreferences.INTERMEDIATE
                .equals(experience)) {

            return Track.SQUAT_INTERMEDIATE;
        }

        if (FitnessPreferences.NO.equals(ability)) {

            return Track.SQUAT_ALTERNATIVE;
        }

        if (level >= PUSHUP_TRANSITION_LEVEL) {

            return Track.SQUAT_DEVELOPMENT;
        }

        return FitnessPreferences.YES.equals(ability)

                ? Track.SQUAT_BEGINNER

                : Track.SQUAT_UNSURE;
    }

    // =====================================
    // SELECT PUSH-UP TRACK
    // =====================================

    private static Track selectPushupTrack(
            Context context,
            long level) {

        String experience =
                FitnessPreferences.getExperience(
                        context,
                        FitnessPreferences.PUSHUP
                );

        String ability =
                FitnessPreferences.getAbility(
                        context,
                        FitnessPreferences.PUSHUP
                );

        if (FitnessPreferences.INTERMEDIATE
                .equals(experience)) {

            return Track.PUSHUP_INTERMEDIATE;
        }

        String previousTrack =
                prefs(context).getString(
                        "last_pushup_track",
                        ""
                );

        boolean previousKnee =
                Track.PUSHUP_KNEE.name()
                        .equals(previousTrack);

        boolean previousTransition =
                Track.PUSHUP_TRANSITION.name()
                        .equals(previousTrack);

        boolean ready =
                FitnessPreferences.YES.equals(ability)

                        || isStandardPushupReady(context);

        if (level >= PUSHUP_TRANSITION_LEVEL

                && ready

                && (previousKnee

                || previousTransition

                || isStandardPushupReady(context))) {

            return Track.PUSHUP_TRANSITION;
        }

        if (FitnessPreferences.YES.equals(ability)) {

            return Track.PUSHUP_BEGINNER_STANDARD;
        }

        return Track.PUSHUP_KNEE;
    }

    // =====================================
    // SELECT PLANK TRACK
    // =====================================

    private static Track selectPlankTrack(
            Context context,
            long level) {

        if (level >= ADVANCED_PLANK_LEVEL

                && isAdvancedPlankReady(context)) {

            return Track.PLANK_ADVANCED;
        }

        String experience =
                FitnessPreferences.getExperience(
                        context,
                        FitnessPreferences.PLANK
                );

        String ability =
                FitnessPreferences.getAbility(
                        context,
                        FitnessPreferences.PLANK
                );

        if (FitnessPreferences.INTERMEDIATE
                .equals(experience)) {

            return Track.PLANK_INTERMEDIATE;
        }

        if (level >= PUSHUP_TRANSITION_LEVEL) {

            return Track.PLANK_DEVELOPMENT;
        }

        return FitnessPreferences.YES.equals(ability)

                ? Track.PLANK_BEGINNER

                : Track.PLANK_UNSURE;
    }

    // =====================================
    // INITIAL WORKOUT TARGETS
    // =====================================

    private static int[] repeat(
            int sets,
            int target) {

        int[] values = new int[sets];

        Arrays.fill(values, target);

        return values;
    }

    private static ExercisePlan initialPlan(
            Context context,
            Track track) {

        int[] targets;

        switch (track) {

            case SQUAT_BEGINNER:

                targets = repeat(2, 4);
                break;

            case SQUAT_UNSURE:

                targets = repeat(2, 2);
                break;

            case SQUAT_ALTERNATIVE:

                targets = new int[0];
                break;

            case SQUAT_INTERMEDIATE:

                targets = repeat(2, 10);
                break;

            case SQUAT_DEVELOPMENT:

                Track previousSquat =
                        FitnessPreferences.YES.equals(
                                FitnessPreferences.getAbility(
                                        context,
                                        FitnessPreferences.SQUAT
                                )
                        )

                                ? Track.SQUAT_BEGINNER

                                : Track.SQUAT_UNSURE;

                ExercisePlan squatFoundation =
                        readTrack(
                                context,
                                previousSquat
                        );

                targets = repeat(
                        2,
                        Math.max(
                                1,
                                squatFoundation.targetPerSet - 1
                        )
                );

                break;

            case PUSHUP_KNEE:
            case PUSHUP_BEGINNER_STANDARD:

                targets = repeat(2, 2);
                break;

            case PUSHUP_TRANSITION:

                targets = repeat(2, 1);
                break;

            case PUSHUP_INTERMEDIATE:

                targets = repeat(1, 5);
                break;

            case PLANK_BEGINNER:

                targets = repeat(2, 3);
                break;

            case PLANK_UNSURE:

                targets = repeat(2, 2);
                break;

            case PLANK_INTERMEDIATE:

                targets = repeat(2, 10);
                break;

            case PLANK_DEVELOPMENT:

                Track previousPlank =
                        FitnessPreferences.YES.equals(
                                FitnessPreferences.getAbility(
                                        context,
                                        FitnessPreferences.PLANK
                                )
                        )

                                ? Track.PLANK_BEGINNER

                                : Track.PLANK_UNSURE;

                ExercisePlan plankFoundation =
                        readTrack(
                                context,
                                previousPlank
                        );

                targets = repeat(
                        2,
                        Math.max(
                                1,
                                plankFoundation.targetPerSet - 1
                        )
                );

                break;

            case PLANK_ADVANCED:

                targets = new int[]{60};
                break;

            case MAINTENANCE_SQUAT:

                targets = new int[]{

                        maintenanceTarget(
                                context,
                                FitnessPreferences.SQUAT,
                                MAX_DAILY_SQUATS
                        )
                };

                break;

            case MAINTENANCE_PUSHUP:

                targets = new int[]{

                        maintenanceTarget(
                                context,
                                FitnessPreferences.PUSHUP,
                                MAX_DAILY_PUSHUPS
                        )
                };

                break;

            case MAINTENANCE_PLANK:

                targets = new int[]{

                        maintenanceTarget(
                                context,
                                FitnessPreferences.PLANK,
                                MAX_DAILY_PLANK_SECONDS
                        )
                };

                break;

            default:

                throw new IllegalStateException(
                        "Unsupported workout track"
                );
        }

        return new ExercisePlan(
                track,
                0,
                targets
        );
    }

    // =====================================
    // SERIALIZE EXERCISE PLAN
    // =====================================

    private static String encode(
            ExercisePlan exercise) {

        StringBuilder result =
                new StringBuilder();

        result.append(exercise.track.name())

                .append("|")

                .append(exercise.completedQuests)

                .append("|");

        for (int i = 0;
             i < exercise.targets.length;
             i++) {

            if (i > 0) {

                result.append(",");
            }

            result.append(exercise.targets[i]);
        }

        return result.toString();
    }

    private static ExercisePlan decode(
            String saved) {

        if (saved == null || saved.isEmpty()) {

            return null;
        }

        try {

            String[] values =
                    saved.split("\\|", -1);

            if (values.length != 3) {

                return null;
            }

            Track track =
                    Track.valueOf(values[0]);

            int completed =
                    Integer.parseInt(values[1]);

            if (values[2].isEmpty()) {

                return new ExercisePlan(
                        track,
                        completed,
                        new int[0]
                );
            }

            String[] numbers =
                    values[2].split(",");

            int[] targets =
                    new int[numbers.length];

            for (int i = 0;
                 i < numbers.length;
                 i++) {

                targets[i] =
                        Integer.parseInt(numbers[i]);

                if (targets[i] <= 0) {

                    return null;
                }
            }

            return new ExercisePlan(
                    track,
                    completed,
                    targets
            );

        } catch (RuntimeException exception) {

            return null;
        }
    }

    private static ExercisePlan readTrack(
            Context context,
            Track track) {

        ExercisePlan saved = decode(

                prefs(context).getString(
                        "track_" + track.name(),
                        null
                )
        );

        if (saved != null && saved.track == track) {

            return saved;
        }

        return initialPlan(context, track);
    }

    // =====================================
    // PER-SET LIMITS
    // =====================================

    private static int perSetLimit(
            ExercisePlan plan,
            long level) {

        switch (plan.track) {

            case SQUAT_BEGINNER:
            case SQUAT_UNSURE:
            case PUSHUP_KNEE:
            case PLANK_BEGINNER:
            case PLANK_UNSURE:

                return 10;

            case SQUAT_DEVELOPMENT:
            case SQUAT_INTERMEDIATE:

                return MAX_SQUATS_PER_SET;

            case PUSHUP_BEGINNER_STANDARD:

                return level < 10

                        ? 10

                        : MAX_PUSHUPS_PER_SET;

            case PUSHUP_TRANSITION:
            case PUSHUP_INTERMEDIATE:

                return MAX_PUSHUPS_PER_SET;

            case PLANK_DEVELOPMENT:
            case PLANK_INTERMEDIATE:

                return MAX_REGULAR_PLANK_SECONDS;

            case PLANK_ADVANCED:

                return MAX_ADVANCED_PLANK_SECONDS;

            default:

                return 0;
        }
    }

    // =====================================
    // LEVEL-BASED SET MILESTONES
    // =====================================

    private static int allowedSets(
            ExercisePlan plan,
            long level) {

        int milestones = (int) Math.min(
                20L,
                level / SET_LEVEL_INTERVAL
        );

        int beginnerMilestones =
                Math.max(0, milestones - 1);

        switch (plan.track) {

            case SQUAT_INTERMEDIATE:

                return Math.min(
                        MAX_SQUAT_SETS,
                        2 + milestones
                );

            case SQUAT_DEVELOPMENT:

                return Math.min(
                        MAX_SQUAT_SETS,
                        2 + beginnerMilestones
                );

            case PUSHUP_INTERMEDIATE:

                return Math.min(
                        MAX_PUSHUP_SETS,
                        1 + milestones
                );

            case PUSHUP_BEGINNER_STANDARD:
            case PUSHUP_TRANSITION:

                return Math.min(
                        MAX_PUSHUP_SETS,
                        2 + beginnerMilestones
                );

            case PLANK_INTERMEDIATE:

                return Math.min(
                        3,
                        2 + milestones
                );

            case PLANK_DEVELOPMENT:

                return Math.min(
                        3,
                        2 + beginnerMilestones
                );

            case PLANK_ADVANCED:

                return 2;

            default:

                return plan.sets;
        }
    }

    private static int totalLimit(
            ExercisePlan plan) {

        switch (plan.variation) {

            case SQUATS:

                return MAX_DAILY_SQUATS;

            case STANDARD_PUSHUPS:

                return MAX_DAILY_PUSHUPS;

            case KNEE_PUSHUPS:

                return 20;

            case PLANK:

                return plan.track ==
                        Track.PLANK_ADVANCED

                        ? 120

                        : 90;

            default:

                return 0;
        }
    }

    // =====================================
    // DISTRIBUTE TARGETS ACROSS SETS
    // =====================================

    private static int[] distribute(
            int total,
            int sets) {

        int[] targets = new int[sets];

        int base = total / sets;

        int remainder = total % sets;

        for (int i = 0; i < sets; i++) {

            targets[i] =
                    base + (i < remainder ? 1 : 0);
        }

        return targets;
    }

    // =====================================
    // ADVANCE WORKOUT DIFFICULTY
    // =====================================

    private static ExercisePlan advance(
            ExercisePlan plan,
            long level) {

        int completed = plan.completedQuests;

        if (completed < Integer.MAX_VALUE) {

            completed++;
        }

        int[] targets = plan.getTargets();

        if (targets.length == 0

                || completed % QUESTS_PER_INCREASE != 0) {

            return new ExercisePlan(
                    plan.track,
                    completed,
                    targets
            );
        }

        // ADVANCED PLANK PROGRESSION

        if (plan.track == Track.PLANK_ADVANCED) {

            if (targets.length == 1) {

                targets = new int[]{60, 10};

            } else {

                targets[1] = Math.min(
                        MAX_ADVANCED_PLANK_SECONDS,
                        targets[1] + 1
                );
            }

            return new ExercisePlan(
                    plan.track,
                    completed,
                    targets
            );
        }

        int perSetCap =
                perSetLimit(plan, level);

        int totalCap =
                totalLimit(plan);

        int total =
                plan.getTotalTarget();

        boolean allSetsAtLimit = true;

        for (int target : targets) {

            if (target < perSetCap) {

                allSetsAtLimit = false;

                break;
            }
        }

        // INTRODUCE AN ADDITIONAL SET

        if (allSetsAtLimit

                && total < totalCap

                && plan.sets < allowedSets(plan, level)) {

            int newSets =
                    plan.sets + 1;

            int redistributedTarget =
                    (total + newSets - 1) / newSets;

            int newTotal = Math.min(
                    totalCap,
                    redistributedTarget * newSets
            );

            targets = distribute(
                    newTotal,
                    newSets
            );

        } else {

            // INCREASE EACH SET

            for (int i = 0;
                 i < targets.length;
                 i++) {

                if (total >= totalCap) {

                    break;
                }

                if (targets[i] < perSetCap) {

                    targets[i]++;

                    total++;
                }
            }
        }

        return new ExercisePlan(
                plan.track,
                completed,
                targets
        );
    }

    // =====================================
    // READ LOCKED DAILY PLAN
    // =====================================

    private static DailyPlan readSavedPlan(
            Context context) {

        SharedPreferences preferences =
                prefs(context);

        String date = preferences.getString(
                "plan_date",
                ""
        );

        ExercisePlan squat = decode(
                preferences.getString(
                        "plan_squat",
                        null
                )
        );

        ExercisePlan pushup = decode(
                preferences.getString(
                        "plan_pushup",
                        null
                )
        );

        ExercisePlan plank = decode(
                preferences.getString(
                        "plan_plank",
                        null
                )
        );

        if (date.isEmpty()

                || squat == null

                || pushup == null

                || plank == null) {

            return null;
        }

        return new DailyPlan(
                date,

                preferences.getLong(
                        "plan_level",
                        1L
                ),

                preferences.getBoolean(
                        "plan_maintenance",
                        false
                ),

                squat,
                pushup,
                plank
        );
    }

    // =====================================
    // SECURE DAILY PLAN STORAGE
    // =====================================

    private static boolean savePlan(
            Context context,
            DailyPlan plan) {

        if (plan == null

                || !UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        String uid =
                UserStorage.getCurrentUserId();

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        if (!plan.isCurrentCycle(context)) {

            return false;
        }

        SharedPreferences preferences =
                UserStorage.getPreferencesForUser(
                        context,
                        PREFS,
                        uid
                );

        SharedPreferences.Editor editor =
                preferences.edit()

                        .putString(
                                "plan_date",
                                plan.dateKey
                        )

                        .putLong(
                                "plan_level",
                                plan.level
                        )

                        .putBoolean(
                                "plan_maintenance",
                                plan.maintenance
                        )

                        .putString(
                                "plan_squat",
                                encode(plan.squat)
                        )

                        .putString(
                                "plan_pushup",
                                encode(plan.pushUp)
                        )

                        .putString(
                                "plan_plank",
                                encode(plan.plank)
                        );

        if (!plan.maintenance) {

            editor.putString(
                    "last_pushup_track",
                    plan.pushUp.track.name()
            );
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        return editor.commit();
    }

    // =====================================
    // SAVE SUCCESSFUL QUEST PROGRESSION
    // =====================================

    private static boolean settlePlan(
            Context context,
            DailyPlan plan) {

        if (plan == null

                || plan.maintenance

                || !plan.canStart()

                || !UserStorage.hasAuthenticatedUser()) {

            return false;
        }

        String uid =
                UserStorage.getCurrentUserId();

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        // PREVENT PROGRESSION DURING
        // INVALID DEVICE TIME

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        if (!DailyQuestProgress.isCompletedOn(
                context,
                calendarForDate(plan.dateKey)
        )) {

            return false;
        }

        SharedPreferences preferences =
                UserStorage.getPreferencesForUser(
                        context,
                        PREFS,
                        uid
                );

        String settledDate =
                preferences.getString(
                        "last_settled_date",
                        ""
                );

        // NEVER SETTLE THE SAME OR AN OLDER PLAN

        if (!settledDate.isEmpty()

                && plan.dateKey.compareTo(
                settledDate
        ) <= 0) {

            return false;
        }

        long level =
                getCurrentLevel(context);

        SharedPreferences.Editor editor =
                preferences.edit();

        for (ExercisePlan exercise :
                plan.getExercises()) {

            ExercisePlan next =
                    advance(exercise, level);

            editor.putString(
                    "track_" + exercise.track.name(),
                    encode(next)
            );
        }

        editor.putString(
                "last_settled_date",
                plan.dateKey
        );

        // FINAL SECURITY CHECK

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        if (!AccountDeletionState.isAccountActive(
                context,
                uid
        )) {

            return false;
        }

        if (!editor.commit()) {

            throw new IllegalStateException(
                    "Unable to save workout progression"
            );
        }

        return true;
    }

    public static synchronized boolean
    recordCompletedQuest(
            Context context,
            DailyPlan plan) {

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return false;
        }

        DailyPlan saved =
                readSavedPlan(context);

        if (!samePlan(saved, plan)) {

            return false;
        }

        return settlePlan(context, saved);
    }

    // =====================================
    // COMPARE WORKOUT PLANS
    // =====================================

    private static boolean samePlan(
            DailyPlan first,
            DailyPlan second) {

        return first != null

                && second != null

                && first.dateKey.equals(second.dateKey)

                && first.level == second.level

                && first.maintenance == second.maintenance

                && encode(first.squat)
                .equals(encode(second.squat))

                && encode(first.pushUp)
                .equals(encode(second.pushUp))

                && encode(first.plank)
                .equals(encode(second.plank));
    }

    public static synchronized boolean isActivePlan(
            Context context,
            DailyPlan plan) {

        return plan != null

                && plan.isCurrentCycle(context)

                && samePlan(
                readSavedPlan(context),
                plan
        );
    }

    // =====================================
    // GENERATE A WORKOUT PLAN WITHOUT SAVING
    // =====================================

    private static DailyPlan generatePlan(
            Context context,
            String cycleKey,
            long level,
            boolean maintenance) {

        if (maintenance) {

            return new DailyPlan(
                    cycleKey,
                    level,
                    true,

                    initialPlan(
                            context,
                            Track.MAINTENANCE_SQUAT
                    ),

                    initialPlan(
                            context,
                            Track.MAINTENANCE_PUSHUP
                    ),

                    initialPlan(
                            context,
                            Track.MAINTENANCE_PLANK
                    )
            );
        }

        return new DailyPlan(
                cycleKey,
                level,
                false,

                readTrack(
                        context,
                        selectSquatTrack(
                                context,
                                level
                        )
                ),

                readTrack(
                        context,
                        selectPushupTrack(
                                context,
                                level
                        )
                ),

                readTrack(
                        context,
                        selectPlankTrack(
                                context,
                                level
                        )
                )
        );
    }

    // =====================================
    // READ-ONLY PLAN DURING INVALID TIME
    // =====================================

    private static DailyPlan getRestrictedPlan(
            Context context,
            DailyPlan saved) {

        // Preserve the existing locked plan.
        // Do not settle or replace it.

        if (saved != null) {

            return saved;
        }

        long level =
                getCurrentLevel(context);

        boolean maintenance =
                level >= MAINTENANCE_LEVEL;

        long lastValidTime =
                TimeSecurityManager.getLastValidTime(
                        context
                );

        Calendar reference =
                Calendar.getInstance();

        if (lastValidTime > 0L) {

            reference.setTimeInMillis(lastValidTime);
        }

        if (!maintenance) {

            int currentMinutes =

                    reference.get(Calendar.HOUR_OF_DAY) * 60

                            + reference.get(Calendar.MINUTE);

            if (currentMinutes <
                    DailyGoalsPreferences.getStartTime(
                            context
                    )) {

                reference.add(
                        Calendar.DAY_OF_YEAR,
                        -1
                );
            }
        }

        String cycleKey =
                QuestCycleManager.getDateKey(
                        reference
                );

        // Read-only preview for the home screen.
        // Starting it is prohibited while time
        // validation fails.

        return generatePlan(
                context,
                cycleKey,
                level,
                maintenance
        );
    }

    // =====================================
    // GET ACTIVE DAILY PLAN
    // =====================================

    public static synchronized DailyPlan getDailyPlan(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            throw new IllegalStateException(
                    "No authenticated workout account"
            );
        }

        DailyPlan saved =
                readSavedPlan(context);

        // INVALID CLOCK:
        // Do not perform progression settlement,
        // schedule activation or plan replacement.

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            return getRestrictedPlan(
                    context,
                    saved
            );
        }

        // PRESERVE THE CURRENT LOCKED PLAN

        if (saved != null) {

            if (saved.isCurrentCycle(context)) {

                return saved;
            }

            // Recover progression if FitX closed
            // after rewarding XP but before
            // saving exercise progression.

            settlePlan(context, saved);
        }

        long level =
                getCurrentLevel(context);

        boolean maintenance =
                level >= MAINTENANCE_LEVEL;

        String cycleKey =
                QuestCycleManager.getCurrentCycleKey(
                        context,
                        maintenance
                );

        return generatePlan(
                context,
                cycleKey,
                level,
                maintenance
        );
    }

    // =====================================
    // START AND LOCK DAILY PLAN
    // =====================================

    public static synchronized DailyPlan startDailyPlan(
            Context context) {

        if (!AccountDeletionState
                .isCurrentAccountActive(context)) {

            throw new IllegalStateException(
                    "Workout account unavailable"
            );
        }

        if (!TimeSecurityManager.canEarnRewards(
                context
        )) {

            throw new IllegalStateException(
                    TimeSecurityManager.getStatusMessage(
                            context
                    )
            );
        }

        DailyPlan plan =
                getDailyPlan(context);

        if (!plan.canStart()

                || !plan.isCurrentCycle(context)) {

            return plan;
        }

        // PREVENT REOPENING COMPLETED
        // OR PREVIOUSLY PASSED QUEST CYCLES

        String lastCompleted =
                DailyQuestProgress.getLastCompletedCycleKey(
                        context
                );

        if (!lastCompleted.isEmpty()

                && plan.dateKey.compareTo(
                lastCompleted
        ) <= 0) {

            return plan;
        }

        if (DailyQuestProgress.isCompletedOn(
                context,
                calendarForDate(plan.dateKey)
        )) {

            return plan;
        }

        if (!isActivePlan(context, plan)) {

            if (!savePlan(context, plan)) {

                throw new IllegalStateException(
                        "Unable to start daily workout"
                );
            }
        }

        return plan;
    }

    // =====================================
    // ACCOUNT DELETION STORAGE BARRIER
    // =====================================

    public static synchronized void awaitStorageIdle() {
    }
}