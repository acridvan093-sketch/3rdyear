package com.ridvan.fitx;

import android.util.Log;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;
import java.util.Locale;

public class PlankDetector {

    private static final String TAG = "FitXPlank";

    public static final int TARGET_SECONDS = 10;

    private static final long TARGET_MS =
            TARGET_SECONDS * 1000L;

    private boolean unlimitedMode = false;
// Body alignment.

    private static final double MIN_BODY_ANGLE = 145.0;

    private static final double MIN_KNEE_ANGLE = 155.0;

// Forearm support.

    private static final double MIN_ELBOW_ANGLE = 55.0;
    private static final double MAX_ELBOW_ANGLE = 145.0;

// Shoulder position.

    private static final double MIN_SHOULDER_ANGLE = 45.0;
    private static final double MAX_SHOULDER_ANGLE = 150.0;

// Sideways body position.

    private static final double MIN_HORIZONTAL_RATIO = 0.80;

// Readiness and timing.

    private static final long START_HOLD_MS = 700L;
    private static final long RESUME_HOLD_MS = 400L;
    private static final long MAX_FRAME_DELTA_MS = 500L;

    private static final long DEBUG_INTERVAL_MS = 500L;

    // Six anatomical left-side landmarks.

    private static final int[] REQUIRED_LANDMARKS = {
            11, 13, 15, 23, 25, 27
    };

    private long elapsedValidMs = 0L;

    private long validSince = 0L;
    private long lastFrameAt = 0L;
    private long lastDebugAt = 0L;

    private boolean running = false;
    private boolean everStarted = false;
    private boolean completed = false;

    public void setUnlimitedMode(boolean enabled) {
        unlimitedMode = enabled;
    }

    // =====================================
    // RESULT
    // =====================================

    public static class Result {

        public final int elapsedSeconds;
        public final boolean bodyVisible;
        public final boolean goodForm;
        public final boolean running;
        public final boolean startedNow;
        public final boolean completed;

        public Result(
                int elapsedSeconds,
                boolean bodyVisible,
                boolean goodForm,
                boolean running,
                boolean startedNow,
                boolean completed) {

            this.elapsedSeconds = elapsedSeconds;
            this.bodyVisible = bodyVisible;
            this.goodForm = goodForm;
            this.running = running;
            this.startedNow = startedNow;
            this.completed = completed;
        }
    }

    // =====================================
    // MAIN PLANK DETECTION
    // =====================================

    public Result update(
            List<NormalizedLandmark> landmarks,
            long now) {

        boolean bodyVisible =
                hasRequiredLandmarks(landmarks);

        if (completed) {

            return makeResult(
                    bodyVisible,
                    bodyVisible,
                    false
            );
        }

        boolean goodForm = false;

        // =================================
        // SIX-LANDMARK POSTURE VALIDATION
        // =================================

        if (bodyVisible) {

            NormalizedLandmark shoulder =
                    landmarks.get(11);

            NormalizedLandmark elbow =
                    landmarks.get(13);

            NormalizedLandmark wrist =
                    landmarks.get(15);

            NormalizedLandmark hip =
                    landmarks.get(23);

            NormalizedLandmark knee =
                    landmarks.get(25);

            NormalizedLandmark ankle =
                    landmarks.get(27);

            // Shoulder - Hip - Knee.

            double bodyAngle =
                    PoseMath.calculateAngle(
                            shoulder,
                            hip,
                            knee
                    );

            // Hip - Knee - Ankle.

            double kneeAngle =
                    PoseMath.calculateAngle(
                            hip,
                            knee,
                            ankle
                    );

            // Shoulder - Elbow - Wrist.

            double elbowAngle =
                    PoseMath.calculateAngle(
                            shoulder,
                            elbow,
                            wrist
                    );

            // Elbow - Shoulder - Hip.

            double shoulderAngle =
                    PoseMath.calculateAngle(
                            elbow,
                            shoulder,
                            hip
                    );

            // The complete body must extend
            // approximately sideways.

            double horizontalDistance =
                    Math.abs(
                            ankle.x() - shoulder.x()
                    );

            double verticalDistance =
                    Math.abs(
                            ankle.y() - shoulder.y()
                    );

            boolean horizontalBody =
                    horizontalDistance >=
                            verticalDistance *
                                    MIN_HORIZONTAL_RATIO;

            double torsoLength = Math.hypot(
                    shoulder.x() - hip.x(),
                    shoulder.y() - hip.y()
            );

            double thighLength = Math.hypot(
                    hip.x() - knee.x(),
                    hip.y() - knee.y()
            );

            double lowerLegLength = Math.hypot(
                    knee.x() - ankle.x(),
                    knee.y() - ankle.y()
            );

            boolean validBodyLength =
                    torsoLength >= 0.04 &&
                            thighLength >= 0.015 &&
                            lowerLegLength >= 0.015;

            // =================================
            // COMPLETE PLANK FORM
            // =================================

            goodForm =
                    Double.isFinite(bodyAngle) &&
                            Double.isFinite(kneeAngle) &&
                            Double.isFinite(elbowAngle) &&
                            Double.isFinite(shoulderAngle) &&

                            bodyAngle >= MIN_BODY_ANGLE &&

                            kneeAngle >= MIN_KNEE_ANGLE &&

                            elbowAngle >= MIN_ELBOW_ANGLE &&
                            elbowAngle <= MAX_ELBOW_ANGLE &&

                            shoulderAngle >= MIN_SHOULDER_ANGLE &&
                            shoulderAngle <= MAX_SHOULDER_ANGLE &&

                            horizontalBody &&

                            validBodyLength;

            // Debug information for calibration.

            if (now - lastDebugAt >=
                    DEBUG_INTERVAL_MS) {

                lastDebugAt = now;

                Log.d(
                        TAG,
                        String.format(
                                Locale.US,

                                "hip=%.1f knee=%.1f " +
                                        "elbow=%.1f shoulder=%.1f " +
                                        "horizontal=%b good=%b " +
                                        "running=%b time=%ds",

                                bodyAngle,
                                kneeAngle,
                                elbowAngle,
                                shoulderAngle,
                                horizontalBody,
                                goodForm,
                                running,
                                elapsedValidMs / 1000L
                        )
                );
            }
        }

        // =================================
        // INCORRECT FORM OR TRACKING LOSS
        // =================================

        if (!goodForm) {

            if (running) {

                Log.i(TAG, "PLANK_PAUSED");
            }

            running = false;

            validSince = 0L;

            lastFrameAt = 0L;

            // Preserve previously verified time.

            return makeResult(
                    bodyVisible,
                    false,
                    false
            );
        }

        // =================================
        // INITIAL READINESS / RECOVERY
        // =================================

        if (!running) {

            if (validSince == 0L) {

                validSince = now;
            }

            long requiredHold =
                    everStarted

                            ? RESUME_HOLD_MS

                            : START_HOLD_MS;

            boolean startedNow = false;

            if (now - validSince >= requiredHold) {

                running = true;

                if (!everStarted) {

                    everStarted = true;

                    startedNow = true;

                    Log.i(TAG, "PLANK_STARTED");

                } else {

                    Log.i(TAG, "PLANK_RESUMED");
                }

                validSince = 0L;
            }

            // Preparation does not earn time.

            lastFrameAt = now;

            return makeResult(
                    true,
                    true,
                    startedNow
            );
        }

        // =================================
        // COUNT VERIFIED HOLD TIME
        // =================================

        long delta =
                now - lastFrameAt;

        if (delta > MAX_FRAME_DELTA_MS) {

            // A long interruption requires
            // readiness confirmation again.

            running = false;

            validSince = now;

            lastFrameAt = now;

            return makeResult(
                    true,
                    true,
                    false
            );
        }

        if (delta > 0L) {

            elapsedValidMs += delta;
        }

        lastFrameAt = now;

        // =================================
        // TARGET COMPLETION
        // =================================

        if (!unlimitedMode &&

                elapsedValidMs >= TARGET_MS) {

            elapsedValidMs = TARGET_MS;

            completed = true;

            running = false;

            Log.i(TAG, "PLANK_COMPLETED");
        }

        return makeResult(
                true,
                true,
                false
        );
    }

    // =====================================
    // LANDMARK VALIDATION
    // =====================================

    private boolean hasRequiredLandmarks(
            List<NormalizedLandmark> landmarks) {

        if (landmarks == null ||

                landmarks.size() <= 27) {

            return false;
        }

        for (int index : REQUIRED_LANDMARKS) {

            NormalizedLandmark point =
                    landmarks.get(index);

            if (!Float.isFinite(point.x()) ||

                    !Float.isFinite(point.y())) {

                return false;
            }

            if (point.x() < 0.02f ||

                    point.x() > 0.98f ||

                    point.y() < 0.02f ||

                    point.y() > 0.98f) {

                return false;
            }

            if (point.visibility().isPresent() &&

                    point.visibility().get() < 0.50f) {

                return false;
            }
        }

        return true;
    }

    // =====================================
    // RESULT
    // =====================================

    private Result makeResult(
            boolean bodyVisible,
            boolean goodForm,
            boolean startedNow) {

        return new Result(

                (int) (elapsedValidMs / 1000L),

                bodyVisible,

                goodForm,

                running,

                startedNow,

                completed
        );
    }

    // =====================================
    // RESET
    // =====================================

    public void reset() {

        elapsedValidMs = 0L;

        validSince = 0L;

        lastFrameAt = 0L;

        lastDebugAt = 0L;

        running = false;

        everStarted = false;

        completed = false;

        Log.i(TAG, "PLANK_RESET");
    }
}