
package com.ridvan.fitx;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import android.os.SystemClock;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ActivityStepTracker implements SensorEventListener {

    // =====================================
    // LOCAL STORAGE
    // =====================================

    private static final String PREFS_NAME =
            "fitx_step_tracking";

    private static final Object STORAGE_LOCK =
            new Object();

    private static final String KEY_LAST_READING =
            "last_step_counter_reading";

    private static final String KEY_LAST_DAY =
            "last_observed_day";

    private static final String STEP_PREFIX =
            "observed_steps_";

    private static final String CALORIE_PREFIX =
            "walking_calories_";

    private static final String DURATION_PREFIX =
            "walking_duration_";

    private static final String PROCESSED_STEP_PREFIX =
            "walking_processed_steps_";

    // =====================================
    // CALORIE-ELIGIBLE STEP STORAGE
    // =====================================

    private static final String ELIGIBLE_STEP_PREFIX =
            "walking_eligible_steps_";

    private static final String EXCLUDED_STEP_PREFIX =
            "walking_excluded_steps_";

    // =====================================
    // TRACKING BOUNDARY STORAGE
    // =====================================

    private static final String KEY_LAST_PROCESS =
            "last_tracking_process";

    private static final String KEY_LAST_GENERATION =
            "last_tracking_generation";

    private static final String KEY_LAST_ELIGIBLE =
            "last_walking_eligible";

    private static final String KEY_LAST_TIMESTAMP =
            "last_sensor_timestamp";

    // =====================================
    // WALKING ESTIMATION SETTINGS
    // =====================================

    private static final double METRES_PER_STEP =
            0.70;

    private static final double REFERENCE_WEIGHT_KG =
            WorkoutMetrics.REFERENCE_WEIGHT_KG;

    private static final double DEFAULT_CADENCE =
            110.0;

    private static final double DEFAULT_WALKING_MET =
            3.8;

    private static final double MIN_CADENCE =
            60.0;

    private static final double MAX_CADENCE =
            140.0;

    private static final double MAX_SAMPLE_SECONDS =
            15.0;

    // =====================================
    // SENSOR
    // =====================================

    private final Context context;

    private final SharedPreferences preferences;
    private final String trackerUserUid;

    private boolean needsFreshBaseline = true;

    private long trackingStartedAtNanos = 0L;
    private final SensorManager sensorManager;

    private final Sensor stepCounter;

    private Runnable onStepsChanged;

    private boolean listening = false;

    // In-memory cadence estimation baseline.

    private long previousSensorTimestamp = -1L;

    private long previousTimedReading = -1L;

    private String previousTimedDay = "";

    // =====================================
    // INITIALIZATION
    // =====================================
    // =====================================
// VALIDATE TRACKER ACCOUNT
// =====================================



    public boolean isCurrentTrackerUser() {

        return AccountDeletionState.isAccountActive(
                context,
                trackerUserUid
        );
    }
    public ActivityStepTracker(Context context) {

        this.context =
                context.getApplicationContext();

        // Capture the account that owns this tracker.

        trackerUserUid =
                UserStorage.getCurrentUserId();

        // Open account-specific step storage.

        preferences =
                UserStorage.getPreferencesForUser(
                        this.context,
                        PREFS_NAME,
                        trackerUserUid
                );

        sensorManager =
                (SensorManager)
                        this.context.getSystemService(
                                Context.SENSOR_SERVICE
                        );

        stepCounter =
                sensorManager != null

                        ? sensorManager.getDefaultSensor(
                        Sensor.TYPE_STEP_COUNTER
                )

                        : null;
    }

    // =====================================
    // SENSOR AVAILABILITY
    // =====================================

    public boolean hasSensor() {

        return stepCounter != null;
    }

    public boolean hasPermission() {

        if (Build.VERSION.SDK_INT <
                Build.VERSION_CODES.Q) {

            return true;
        }

        return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    // =====================================
    // START TRACKING
    // =====================================

// =====================================
// START ACCOUNT-SPECIFIC TRACKING
// =====================================

    public void start(Runnable callback) {

        if (!isCurrentTrackerUser()) {

            stop();

            return;
        }

        onStepsChanged = callback;

        if (listening
                || !hasSensor()
                || !hasPermission()) {

            return;
        }

        resetTimingBaseline();

        // Establish a new sensor baseline whenever
        // tracking starts.

        needsFreshBaseline = true;

        trackingStartedAtNanos =
                SystemClock.elapsedRealtimeNanos();

        try {

            listening =
                    sensorManager.registerListener(
                            this,
                            stepCounter,
                            SensorManager.SENSOR_DELAY_NORMAL
                    );

        } catch (SecurityException exception) {

            listening = false;
        }
    }
    // =====================================
    // STOP TRACKING
    // =====================================

    // =====================================
// STOP TRACKING
// =====================================

    public void stop() {

        if (sensorManager != null && listening) {

            sensorManager.unregisterListener(this);
        }

        listening = false;

        onStepsChanged = null;

        needsFreshBaseline = true;

        trackingStartedAtNanos = 0L;

        resetTimingBaseline();
    }

    private void resetTimingBaseline() {

        previousSensorTimestamp = -1L;

        previousTimedReading = -1L;

        previousTimedDay = "";
    }

    // =====================================
    // SENSOR EVENT
    // =====================================

// =====================================
// ACCOUNT-SPECIFIC SENSOR EVENTS
// =====================================

    @Override
    public void onSensorChanged(SensorEvent event) {

        // Stop an outdated tracker after logout
        // or an account switch.

        if (!isCurrentTrackerUser()) {

            stop();

            return;
        }

        if (!listening
                || event.sensor.getType() !=
                Sensor.TYPE_STEP_COUNTER) {

            return;
        }

        if (event.values.length == 0
                || !Float.isFinite(event.values[0])
                || event.values[0] < 0f
                || event.timestamp <= 0L) {

            return;
        }

        // Ignore sensor events generated before
        // this tracking session started.

        if (event.timestamp < trackingStartedAtNanos) {

            return;
        }

        long currentReading =
                (long) event.values[0];

        long currentTimestamp =
                event.timestamp;

        String today = todayKey();

        synchronized (STORAGE_LOCK) {

            if (!isCurrentTrackerUser()) {

                stop();

                return;
            }

            // The first valid reading establishes
            // a baseline without awarding old steps.

            if (needsFreshBaseline) {

                clearSensorBaseline();

                needsFreshBaseline = false;
            }

            processStepReading(
                    currentReading,
                    currentTimestamp,
                    today
            );
        }

        if (onStepsChanged != null
                && isCurrentTrackerUser()) {

            onStepsChanged.run();
        }
    }
    // =====================================
// RESET SENSOR BASELINE
// =====================================

    private void clearSensorBaseline() {

        preferences.edit()

                .remove(KEY_LAST_READING)

                .remove(KEY_LAST_DAY)

                .remove(KEY_LAST_PROCESS)

                .remove(KEY_LAST_GENERATION)

                .remove(KEY_LAST_ELIGIBLE)

                .remove(KEY_LAST_TIMESTAMP)

                .apply();

        resetTimingBaseline();
    }
    // =====================================
    // PROCESS STEP READING
    // =====================================

    private void processStepReading(
            long currentReading,
            long currentTimestamp,
            String today) {

        // Capture the current tracking state
        // from ActivityCaloriesManager.

        ActivityCaloriesManager.StepBoundary
                currentBoundary =
                ActivityCaloriesManager.captureStepBoundary(
                        currentTimestamp
                );

        // =====================================
        // PREVIOUS SENSOR DATA
        // =====================================

        long previousReading =
                preferences.getLong(
                        KEY_LAST_READING,
                        -1L
                );

        String previousDay =
                preferences.getString(
                        KEY_LAST_DAY,
                        ""
                );

        // =====================================
        // PREVIOUS TRACKING BOUNDARY
        // =====================================

        String previousProcess =
                preferences.getString(
                        KEY_LAST_PROCESS,
                        ""
                );

        long previousGeneration =
                preferences.getLong(
                        KEY_LAST_GENERATION,
                        -1L
                );

        boolean previousEligible =
                preferences.getBoolean(
                        KEY_LAST_ELIGIBLE,
                        false
                );

        long previousTimestamp =
                preferences.getLong(
                        KEY_LAST_TIMESTAMP,
                        -1L
                );

        boolean sameProcess =
                currentBoundary.processId.equals(
                        previousProcess
                );

        // Reject out-of-order events from the
        // same application process.

        if (sameProcess &&
                previousTimestamp > 0L &&
                currentTimestamp < previousTimestamp) {

            return;
        }

        // =====================================
        // DAILY STORAGE KEYS
        // =====================================

        String stepsKey =
                STEP_PREFIX + today;

        String caloriesKey =
                CALORIE_PREFIX + today;

        String durationKey =
                DURATION_PREFIX + today;

        String processedKey =
                PROCESSED_STEP_PREFIX + today;

        String eligibleKey =
                ELIGIBLE_STEP_PREFIX + today;

        String excludedKey =
                EXCLUDED_STEP_PREFIX + today;

        // =====================================
        // EXISTING DAILY DATA
        // =====================================

        long dailySteps =
                Math.max(
                        0L,
                        preferences.getLong(
                                stepsKey,
                                0L
                        )
                );

        long processedSteps =
                Math.max(
                        0L,
                        preferences.getLong(
                                processedKey,
                                0L
                        )
                );

        long eligibleSteps =
                Math.max(
                        0L,
                        preferences.getLong(
                                eligibleKey,
                                0L
                        )
                );

        long excludedSteps =
                Math.max(
                        0L,
                        preferences.getLong(
                                excludedKey,
                                0L
                        )
                );

        double dailyCalories =
                sanitizeValue(
                        preferences.getFloat(
                                caloriesKey,
                                0f
                        )
                );

        double dailyDuration =
                sanitizeValue(
                        preferences.getFloat(
                                durationKey,
                                0f
                        )
                );

        // =====================================
        // MIGRATE EXISTING STEP HISTORY
        // =====================================

        // Preserve previously calculated walking
        // calories and durations.
        //
        // Older raw step history without MET data
        // is migrated using the fallback estimate.
        //
        // Historical overlap cannot be determined.

        long legacyUnprocessedSteps =
                Math.max(
                        0L,
                        dailySteps - processedSteps
                );

        if (legacyUnprocessedSteps > 0L) {

            dailyCalories +=
                    estimateWalkingCalories(
                            legacyUnprocessedSteps
                    );

            dailyDuration +=
                    estimateWalkingMinutes(
                            legacyUnprocessedSteps
                    );
        }

        // Previously processed steps from older
        // versions are considered legacy eligible
        // steps if classification does not exist.

        if (!preferences.contains(eligibleKey)
                && !preferences.contains(excludedKey)) {

            eligibleSteps = dailySteps;

            excludedSteps = 0L;

        } else {

            eligibleSteps += legacyUnprocessedSteps;
        }

        // =====================================
        // CALCULATE NEW SENSOR STEPS
        // =====================================

        long newSteps = 0L;

        boolean sameDay =
                today.equals(previousDay);

        boolean sensorCounterValid =
                previousReading >= 0L &&
                        currentReading >= previousReading;

        boolean timestampReset =
                previousTimestamp > 0L &&
                        currentTimestamp < previousTimestamp;

        if (sameDay &&
                sensorCounterValid &&
                !timestampReset) {

            newSteps =
                    currentReading - previousReading;
        }

        // A new day, sensor reset or reboot
        // establishes a fresh sensor baseline.

        // =====================================
        // VALIDATE WALKING INTERVAL
        // =====================================

        boolean walkingIntervalAllowed =
                newSteps > 0L

                        && ActivityCaloriesManager
                        .canCountWalkingInterval(

                                previousProcess,

                                previousGeneration,

                                previousEligible,

                                previousTimestamp,

                                currentBoundary
                        );

        // =====================================
        // PROCESS NEW STEPS
        // =====================================

        if (newSteps > 0L) {

            // Always preserve observed step counts.

            dailySteps += newSteps;

            if (walkingIntervalAllowed) {

                // Only eligible steps contribute
                // to walking calories.

                eligibleSteps += newSteps;

                double cadence =
                        DEFAULT_CADENCE;

                double walkingMet =
                        DEFAULT_WALKING_MET;

                // =====================================
                // ESTIMATE CADENCE
                // =====================================

                boolean timingAvailable =
                        previousSensorTimestamp > 0L

                                && previousTimedReading ==
                                previousReading

                                && today.equals(
                                previousTimedDay
                        )

                                && currentTimestamp >
                                previousSensorTimestamp;

                if (timingAvailable) {

                    double elapsedSeconds =
                            (currentTimestamp
                                    - previousSensorTimestamp)
                                    / 1_000_000_000.0;

                    if (elapsedSeconds > 0.0 &&
                            elapsedSeconds <=
                                    MAX_SAMPLE_SECONDS) {

                        double observedCadence =
                                newSteps * 60.0
                                        / elapsedSeconds;

                        if (observedCadence >= MIN_CADENCE
                                && observedCadence <=
                                MAX_CADENCE) {

                            cadence =
                                    observedCadence;

                            walkingMet =
                                    getWalkingMet(
                                            cadence
                                    );
                        }
                    }
                }

                // =====================================
                // CALCULATE WALKING MET CALORIES
                // =====================================

                double walkingMinutes =
                        newSteps / cadence;

                double activeCalories =
                        ActivityCaloriesManager
                                .calculateActiveCalories(
                                        walkingMet,
                                        REFERENCE_WEIGHT_KG,
                                        walkingMinutes
                                );

                dailyCalories += activeCalories;

                dailyDuration += walkingMinutes;

            } else {

                // These steps may overlap a camera
                // workout or an unknown interval.
                //
                // Preserve the steps without adding
                // walking duration or calories.

                excludedSteps += newSteps;
            }
        }

        // =====================================
        // SAVE ALL TRACKING DATA
        // =====================================

        preferences.edit()

                .putLong(
                        stepsKey,
                        dailySteps
                )

                .putLong(
                        eligibleKey,
                        eligibleSteps
                )

                .putLong(
                        excludedKey,
                        excludedSteps
                )

                .putFloat(
                        caloriesKey,
                        (float) dailyCalories
                )

                .putFloat(
                        durationKey,
                        (float) dailyDuration
                )

                // Mark ALL steps as processed.
                //
                // Excluded steps must never be
                // estimated again by legacy fallback.

                .putLong(
                        processedKey,
                        dailySteps
                )

                // Sensor baseline.

                .putLong(
                        KEY_LAST_READING,
                        currentReading
                )

                .putString(
                        KEY_LAST_DAY,
                        today
                )

                // Tracking boundary.

                .putString(
                        KEY_LAST_PROCESS,
                        currentBoundary.processId
                )

                .putLong(
                        KEY_LAST_GENERATION,
                        currentBoundary.generation
                )

                .putBoolean(
                        KEY_LAST_ELIGIBLE,
                        currentBoundary.walkingEligible
                )

                .putLong(
                        KEY_LAST_TIMESTAMP,
                        currentTimestamp
                )

                .apply();

        // =====================================
        // UPDATE CADENCE BASELINE
        // =====================================

        if (!walkingIntervalAllowed &&
                newSteps > 0L) {

            resetTimingBaseline();
        }

        if (previousTimedReading != currentReading ||
                !today.equals(previousTimedDay) ||
                previousSensorTimestamp < 0L) {

            previousSensorTimestamp =
                    currentTimestamp;

            previousTimedReading =
                    currentReading;

            previousTimedDay =
                    today;
        }
    }

    @Override
    public void onAccuracyChanged(
            Sensor sensor,
            int accuracy) {

        // No additional handling required.
    }

    // =====================================
    // CADENCE TO ESTIMATED MET
    // =====================================

    private static double getWalkingMet(
            double cadence) {

        double speedKmh =
                cadence
                        * METRES_PER_STEP
                        * 60.0
                        / 1000.0;

        if (speedKmh < 3.2) {

            return 2.3;

        } else if (speedKmh < 4.0) {

            return 2.8;

        } else if (speedKmh < 4.5) {

            return 3.0;

        } else if (speedKmh < 5.6) {

            return 3.8;

        } else {

            return 4.8;
        }
    }

    // =====================================
    // SHARED CALORIE FORMULA
    // =====================================

    public static double calculateActiveCalories(
            double met,
            double weightKg,
            double durationMinutes) {

        return ActivityCaloriesManager
                .calculateActiveCalories(
                        met,
                        weightKg,
                        durationMinutes
                );
    }

    // =====================================
    // FALLBACK WALKING DURATION
    // =====================================

    public static double estimateWalkingMinutes(
            long steps) {

        return Math.max(
                0L,
                steps
        ) / DEFAULT_CADENCE;
    }

    // =====================================
    // FALLBACK WALKING CALORIES
    // =====================================

    public static double estimateWalkingCalories(
            long steps) {

        return calculateActiveCalories(
                DEFAULT_WALKING_MET,
                REFERENCE_WEIGHT_KG,
                estimateWalkingMinutes(steps)
        );
    }

    // =====================================
    // LEGACY METHOD COMPATIBILITY
    // =====================================

    // This estimates calories from a raw step count.
    // It cannot identify workout overlap.
    //
    // Use the stored daily calorie methods instead
    // when displaying the actual dashboard.

    public static int estimateCalories(long steps) {

        return roundCalories(
                estimateWalkingCalories(steps)
        );
    }

    // =====================================
    // STEP DATA AVAILABILITY
    // =====================================

    public boolean hasTodaySample() {

        return hasSampleForDay(
                todayKey()
        );
    }

    public boolean hasSampleForDay(String date) {

        return date != null
                && preferences.contains(
                STEP_PREFIX + date
        );
    }

    // =====================================
    // DAILY OBSERVED STEPS
    // =====================================

    public long getStepsForDay(String date) {

        if (date == null) {

            return 0L;
        }

        return Math.max(
                0L,
                preferences.getLong(
                        STEP_PREFIX + date,
                        0L
                )
        );
    }

    public long getTodaySteps() {

        return getStepsForDay(
                todayKey()
        );
    }

    // =====================================
    // CALORIE-ELIGIBLE STEPS
    // =====================================

    public long getEligibleStepsForDay(
            String date) {

        if (date == null) {

            return 0L;
        }

        return Math.max(
                0L,
                preferences.getLong(
                        ELIGIBLE_STEP_PREFIX + date,

                        // Older days have no separate
                        // eligible-step classification.

                        getStepsForDay(date)
                )
        );
    }

    public long getTodayEligibleSteps() {

        return getEligibleStepsForDay(
                todayKey()
        );
    }

    // =====================================
    // EXCLUDED STEPS
    // =====================================

    public long getExcludedStepsForDay(
            String date) {

        if (date == null) {

            return 0L;
        }

        return Math.max(
                0L,
                preferences.getLong(
                        EXCLUDED_STEP_PREFIX + date,
                        0L
                )
        );
    }

    public long getTodayExcludedSteps() {

        return getExcludedStepsForDay(
                todayKey()
        );
    }

    // =====================================
    // DAILY WALKING CALORIES
    // =====================================

    public double getWalkingCaloriesForDay(
            String date) {

        if (date == null) {

            return 0.0;
        }

        synchronized (STORAGE_LOCK) {
            if (!isCurrentTrackerUser()) {

                return 0.0;
            }

            long steps =
                    getStepsForDay(date);

            long processedSteps =
                    Math.max(
                            0L,
                            preferences.getLong(
                                    PROCESSED_STEP_PREFIX
                                            + date,
                                    0L
                            )
                    );

            double savedCalories =
                    sanitizeValue(
                            preferences.getFloat(
                                    CALORIE_PREFIX + date,
                                    0f
                            )
                    );

            // Fallback only for unprocessed
            // historical step data.
            //
            // Excluded steps are already marked
            // as processed and will not be added.

            long unprocessedSteps =
                    Math.max(
                            0L,
                            steps - processedSteps
                    );

            return savedCalories
                    + estimateWalkingCalories(
                    unprocessedSteps
            );
        }
    }

    public double getTodayWalkingCalories() {

        return getWalkingCaloriesForDay(
                todayKey()
        );
    }

    // =====================================
    // DAILY WALKING DURATION
    // =====================================

    public double getWalkingDurationForDay(
            String date) {

        if (date == null) {

            return 0.0;
        }

        synchronized (STORAGE_LOCK) {
            if (!isCurrentTrackerUser()) {

                return 0.0;
            }

            long steps =
                    getStepsForDay(date);

            long processedSteps =
                    Math.max(
                            0L,
                            preferences.getLong(
                                    PROCESSED_STEP_PREFIX
                                            + date,
                                    0L
                            )
                    );

            double savedDuration =
                    sanitizeValue(
                            preferences.getFloat(
                                    DURATION_PREFIX + date,
                                    0f
                            )
                    );

            long unprocessedSteps =
                    Math.max(
                            0L,
                            steps - processedSteps
                    );

            return savedDuration
                    + estimateWalkingMinutes(
                    unprocessedSteps
            );
        }
    }

    public double getTodayWalkingMinutes() {

        return getWalkingDurationForDay(
                todayKey()
        );
    }

    // =====================================
    // WEEKLY CALENDAR
    // =====================================

    private Calendar getCurrentWeekStart() {

        Calendar calendar =
                Calendar.getInstance();

        int dayOfWeek =
                calendar.get(Calendar.DAY_OF_WEEK);

        int daysSinceMonday =
                (dayOfWeek + 5) % 7;

        calendar.add(
                Calendar.DAY_OF_YEAR,
                -daysSinceMonday
        );

        return calendar;
    }

    // =====================================
    // WEEKLY OBSERVED STEPS
    // =====================================

    public int[] getWeeklySteps() {

        int[] weeklySteps =
                new int[7];

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(
                            calendar.getTime()
                    );

            weeklySteps[i] =
                    (int) Math.min(
                            Integer.MAX_VALUE,
                            getStepsForDay(date)
                    );

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return weeklySteps;
    }

    // =====================================
    // WEEKLY WALKING CALORIES
    // =====================================

    public int[] getWeeklyCalories() {

        int[] calories =
                new int[7];

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(
                            calendar.getTime()
                    );

            calories[i] =
                    roundCalories(
                            getWalkingCaloriesForDay(
                                    date
                            )
                    );

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return calories;
    }

    // =====================================
    // WEEKLY TOTAL STEPS
    // =====================================

    public long getWeeklyTotalSteps() {

        long total = 0L;

        for (int steps : getWeeklySteps()) {

            total += steps;
        }

        return total;
    }

    // =====================================
    // WEEKLY ELIGIBLE STEPS
    // =====================================

    public long getWeeklyEligibleSteps() {

        long total = 0L;

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            total += getEligibleStepsForDay(
                    formatDate(
                            calendar.getTime()
                    )
            );

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return total;
    }

    // =====================================
    // WEEKLY EXCLUDED STEPS
    // =====================================

    public long getWeeklyExcludedSteps() {

        long total = 0L;

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            total += getExcludedStepsForDay(
                    formatDate(
                            calendar.getTime()
                    )
            );

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return total;
    }

    // =====================================
    // WEEKLY TOTAL WALKING CALORIES
    // =====================================

    public int getWeeklyTotalCalories() {

        double total = 0.0;

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(
                            calendar.getTime()
                    );

            total +=
                    getWalkingCaloriesForDay(date);

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return roundCalories(total);
    }

    // =====================================
    // WEEKLY WALKING DURATION
    // =====================================

    public double getWeeklyWalkingMinutes() {

        double total = 0.0;

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(
                            calendar.getTime()
                    );

            total +=
                    getWalkingDurationForDay(date);

            calendar.add(
                    Calendar.DAY_OF_YEAR,
                    1
            );
        }

        return total;
    }

    // =====================================
    // WEEKLY DISTANCE
    // =====================================

    public double getWeeklyDistanceKm() {

        return estimateDistanceKm(
                getWeeklyTotalSteps()
        );
    }

    public static double estimateDistanceKm(
            long steps) {

        return Math.max(
                0L,
                steps
        ) * METRES_PER_STEP / 1000.0;
    }

    // =====================================
    // SANITIZE VALUES
    // =====================================

    private static double sanitizeValue(
            double value) {

        if (!Double.isFinite(value) ||
                value < 0.0) {

            return 0.0;
        }

        return value;
    }

    // =====================================
    // ROUND CALORIES
    // =====================================

    private static int roundCalories(
            double calories) {

        return (int) Math.min(
                Integer.MAX_VALUE,
                Math.round(
                        sanitizeValue(calories)
                )
        );
    }

    // =====================================
    // DATE HELPERS
    // =====================================

    private static String todayKey() {

        return formatDate(
                new Date()
        );
    }

    private static String formatDate(
            Date date) {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(date);
    }
    // =====================================
// WAIT FOR ACTIVE STEP STORAGE UPDATES
// =====================================

    static void awaitStorageIdle() {

        synchronized (STORAGE_LOCK) {

            // Wait for existing step storage
            // operations to finish.
        }
    }
    // =====================================
// CHECK SENSOR TRACKING STATUS
// =====================================

    public boolean isListening() {

        return listening;
    }
}
