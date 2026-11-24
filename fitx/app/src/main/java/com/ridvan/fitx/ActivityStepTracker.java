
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

public class ActivityStepTracker
        implements SensorEventListener {

    // =====================================
    // LOCAL STORAGE
    // =====================================

    private static final String PREFS_NAME =
            "fitx_step_tracking";

    private static final String KEY_LAST_READING =
            "last_step_counter_reading";

    private static final String KEY_LAST_DAY =
            "last_observed_day";

    private static final String STEP_PREFIX =
            "observed_steps_";

    // Walking MET history.

    private static final String CALORIE_PREFIX =
            "walking_calories_";

    private static final String DURATION_PREFIX =
            "walking_duration_";

    private static final String PROCESSED_STEP_PREFIX =
            "walking_processed_steps_";

    // =====================================
    // WALKING ESTIMATION SETTINGS
    // =====================================

    private static final double METRES_PER_STEP =
            0.70;

    private static final double REFERENCE_WEIGHT_KG =
            WorkoutMetrics.REFERENCE_WEIGHT_KG;

    // Fallback when reliable cadence is unavailable.

    private static final double DEFAULT_CADENCE =
            110.0;

    private static final double DEFAULT_WALKING_MET =
            3.8;

    // Plausible walking cadence range.

    private static final double MIN_CADENCE =
            60.0;

    private static final double MAX_CADENCE =
            140.0;

    // Only estimate cadence from short intervals.

    private static final double MAX_SAMPLE_SECONDS =
            15.0;

    // =====================================
    // SENSOR
    // =====================================

    private final Context context;

    private final SharedPreferences preferences;

    private final SensorManager sensorManager;

    private final Sensor stepCounter;

    private Runnable onStepsChanged;

    private boolean listening = false;

    // In-memory timing baseline.
    // Reset whenever sensor observation stops.

    private long previousSensorTimestamp = -1L;

    private long previousTimedReading = -1L;

    private String previousTimedDay = "";

    // =====================================
    // INITIALIZATION
    // =====================================

    public ActivityStepTracker(Context context) {

        this.context =
                context.getApplicationContext();

        preferences =
                this.context.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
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
    // START STEP TRACKING
    // =====================================

    public void start(Runnable callback) {

        onStepsChanged = callback;

        if (listening ||
                !hasSensor() ||
                !hasPermission()) {

            return;
        }

        resetTimingBaseline();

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
    // STOP STEP TRACKING
    // =====================================

    public void stop() {

        if (sensorManager != null && listening) {

            sensorManager.unregisterListener(this);
        }

        listening = false;

        onStepsChanged = null;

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

    @Override
    public void onSensorChanged(SensorEvent event) {

        if (!listening ||
                event.sensor.getType() !=
                        Sensor.TYPE_STEP_COUNTER) {

            return;
        }

        if (event.values.length == 0 ||
                !Float.isFinite(event.values[0]) ||
                event.values[0] < 0) {

            return;
        }

        long currentReading =
                (long) event.values[0];

        long currentTimestamp =
                event.timestamp;

        String today = todayKey();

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

        String stepsKey =
                STEP_PREFIX + today;

        long currentDailySteps =
                preferences.getLong(
                        stepsKey,
                        0L
                );

        long newSteps = 0L;

        // Only calculate differences belonging
        // to the same observed calendar day.

        if (previousReading >= 0L &&
                today.equals(previousDay) &&
                currentReading >= previousReading) {

            newSteps =
                    currentReading - previousReading;
        }

        // =====================================
        // EXISTING WALKING HISTORY
        // =====================================

        String caloriesKey =
                CALORIE_PREFIX + today;

        String durationKey =
                DURATION_PREFIX + today;

        String processedKey =
                PROCESSED_STEP_PREFIX + today;

        double dailyCalories =
                getWalkingCaloriesForDay(today);

        double dailyDuration =
                getWalkingDurationForDay(today);

        // =====================================
        // PROCESS NEW STEPS
        // =====================================

        if (newSteps > 0L) {

            double cadence = DEFAULT_CADENCE;

            double walkingMet =
                    DEFAULT_WALKING_MET;

            // Only use timestamps from consecutive
            // observations in this tracking session.

            boolean timingAvailable =
                    previousSensorTimestamp > 0L &&
                            previousTimedReading ==
                                    previousReading &&
                            today.equals(previousTimedDay) &&
                            currentTimestamp >
                                    previousSensorTimestamp;

            if (timingAvailable) {

                double elapsedSeconds =
                        (currentTimestamp -
                                previousSensorTimestamp)
                                / 1_000_000_000.0;

                // Avoid treating long idle intervals
                // as continuous walking.

                if (elapsedSeconds > 0.0 &&
                        elapsedSeconds <=
                                MAX_SAMPLE_SECONDS) {

                    double observedCadence =
                            newSteps * 60.0
                                    / elapsedSeconds;

                    if (observedCadence >= MIN_CADENCE &&
                            observedCadence <= MAX_CADENCE) {

                        cadence = observedCadence;

                        walkingMet =
                                getWalkingMet(cadence);
                    }
                }
            }

            // Estimate walking duration from
            // step count and selected cadence.

            double walkingMinutes =
                    newSteps / cadence;

            double activeCalories =
                    calculateActiveCalories(
                            walkingMet,
                            REFERENCE_WEIGHT_KG,
                            walkingMinutes
                    );

            currentDailySteps += newSteps;

            dailyCalories += activeCalories;

            dailyDuration += walkingMinutes;
        }

        // =====================================
        // SAVE DAILY STEP AND MET DATA
        // =====================================

        preferences.edit()

                .putLong(
                        stepsKey,
                        currentDailySteps
                )

                .putLong(
                        KEY_LAST_READING,
                        currentReading
                )

                .putString(
                        KEY_LAST_DAY,
                        today
                )

                .putFloat(
                        caloriesKey,
                        (float) dailyCalories
                )

                .putFloat(
                        durationKey,
                        (float) dailyDuration
                )

                .putLong(
                        processedKey,
                        currentDailySteps
                )

                .apply();

        // Update the in-memory timing baseline
        // only when the counter changes.

        if (previousTimedReading != currentReading ||
                !today.equals(previousTimedDay)) {

            previousSensorTimestamp =
                    currentTimestamp;

            previousTimedReading =
                    currentReading;

            previousTimedDay =
                    today;
        }

        if (onStepsChanged != null) {

            onStepsChanged.run();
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

        // Approximate speed using our
        // temporary reference step length.

        double speedKmh =
                cadence * METRES_PER_STEP
                        * 60.0 / 1000.0;

        // Approximate level-ground MET bands.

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
    // ACTIVE CALORIE FORMULA
    // =====================================

    public static double calculateActiveCalories(
            double met,
            double weightKg,
            double durationMinutes) {

        if (!Double.isFinite(met) ||
                !Double.isFinite(weightKg) ||
                !Double.isFinite(durationMinutes) ||
                met <= 1.0 ||
                weightKg <= 0.0 ||
                durationMinutes <= 0.0) {

            return 0.0;
        }

        return (met - 1.0)
                * 3.5
                * weightKg
                * durationMinutes
                / 200.0;
    }

    // =====================================
    // FALLBACK MET ESTIMATION
    // =====================================

    public static double estimateWalkingMinutes(
            long steps) {

        return Math.max(
                0L,
                steps
        ) / DEFAULT_CADENCE;
    }

    public static double estimateWalkingCalories(
            long steps) {

        return calculateActiveCalories(
                DEFAULT_WALKING_MET,
                REFERENCE_WEIGHT_KG,
                estimateWalkingMinutes(steps)
        );
    }

    // =====================================
    // BACKWARD COMPATIBILITY
    // =====================================

    public static int estimateCalories(long steps) {

        return roundCalories(
                estimateWalkingCalories(steps)
        );
    }

    // =====================================
    // DAILY STEP DATA
    // =====================================

    public boolean hasTodaySample() {

        return preferences.contains(
                STEP_PREFIX + todayKey()
        );
    }

    public long getTodaySteps() {

        return preferences.getLong(
                STEP_PREFIX + todayKey(),
                0L
        );
    }

    // =====================================
    // DAILY WALKING CALORIES
    // =====================================

    public double getWalkingCaloriesForDay(
            String date) {

        long steps =
                preferences.getLong(
                        STEP_PREFIX + date,
                        0L
                );

        long processedSteps =
                preferences.getLong(
                        PROCESSED_STEP_PREFIX + date,
                        0L
                );

        double savedCalories =
                preferences.getFloat(
                        CALORIE_PREFIX + date,
                        0f
                );

        // Estimate previously recorded steps
        // from older versions of FitX.

        long unprocessedSteps =
                Math.max(
                        0L,
                        steps - processedSteps
                );

        return savedCalories +
                estimateWalkingCalories(
                        unprocessedSteps
                );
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

        long steps =
                preferences.getLong(
                        STEP_PREFIX + date,
                        0L
                );

        long processedSteps =
                preferences.getLong(
                        PROCESSED_STEP_PREFIX + date,
                        0L
                );

        double savedDuration =
                preferences.getFloat(
                        DURATION_PREFIX + date,
                        0f
                );

        long unprocessedSteps =
                Math.max(
                        0L,
                        steps - processedSteps
                );

        return savedDuration +
                estimateWalkingMinutes(
                        unprocessedSteps
                );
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
    // WEEKLY STEPS
    // =====================================

    public int[] getWeeklySteps() {

        int[] weeklySteps = new int[7];

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(calendar.getTime());

            long steps =
                    preferences.getLong(
                            STEP_PREFIX + date,
                            0L
                    );

            weeklySteps[i] =
                    (int) Math.min(
                            Integer.MAX_VALUE,
                            Math.max(0L, steps)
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

        int[] calories = new int[7];

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(calendar.getTime());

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
    // WEEKLY TOTAL WALKING CALORIES
    // =====================================

    public int getWeeklyTotalCalories() {

        double total = 0.0;

        Calendar calendar =
                getCurrentWeekStart();

        for (int i = 0; i < 7; i++) {

            String date =
                    formatDate(calendar.getTime());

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
                    formatDate(calendar.getTime());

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
    // WALKING DISTANCE
    // =====================================

    public double getWeeklyDistanceKm() {

        return estimateDistanceKm(
                getWeeklyTotalSteps()
        );
    }

    public static double estimateDistanceKm(
            long steps) {

        return Math.max(0L, steps)
                * METRES_PER_STEP
                / 1000.0;
    }

    // =====================================
    // ROUND CALORIES
    // =====================================

    private static int roundCalories(
            double calories) {

        return (int) Math.min(
                Integer.MAX_VALUE,
                Math.round(
                        Math.max(0.0, calories)
                )
        );
    }

    // =====================================
    // DATE HELPERS
    // =====================================

    private static String todayKey() {

        return formatDate(new Date());
    }

    private static String formatDate(Date date) {

        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(date);
    }
}
