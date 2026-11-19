
package com.ridvan.fitx;

import android.util.Log;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;
import java.util.Locale;

public class PlankDetector {

    private static final String TAG = "FitXPlank";

    // Testing target.
    public static final int TARGET_SECONDS = 10;
    private boolean unlimitedMode = false;

    public void setUnlimitedMode(boolean enabled) {
        unlimitedMode = enabled;
    }

    private static final long TARGET_MS =
            TARGET_SECONDS * 1000L;

    // Body alignment:
    // Left shoulder -> left hip -> left knee.
    private static final double MIN_BODY_ANGLE = 155;

    // Forearm support:
    // Left shoulder -> left elbow -> left wrist.
    private static final double MIN_ELBOW_ANGLE = 60;
    private static final double MAX_ELBOW_ANGLE = 135;

    // Helps distinguish plank from standing.
    private static final double MIN_SHOULDER_ANGLE = 50;
    private static final double MAX_SHOULDER_ANGLE = 145;

    // Require a stable position to start.
    private static final long START_HOLD_MS = 1200;

    // Require stability before resuming.
    private static final long RESUME_HOLD_MS = 600;

    // Prevent counting large gaps between frames.
    private static final long MAX_FRAME_DELTA_MS = 250;

    private static final long DEBUG_INTERVAL_MS = 500;

    // Required five anatomical left-side landmarks.
    private static final int[] REQUIRED_LANDMARKS = {
            11, 13, 15, 23, 25
    };

    private long elapsedValidMs = 0;

    private long validSince = 0;
    private long lastFrameAt = 0;
    private long lastDebugAt = 0;

    private boolean running = false;
    private boolean everStarted = false;
    private boolean completed = false;

    // -----------------------------------------
    // RESULT CLASS
    // -----------------------------------------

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

    // -----------------------------------------
    // MAIN PLANK DETECTION
    // -----------------------------------------

    public Result update(
            List<NormalizedLandmark> landmarks,
            long now) {

        if (completed) {
            return makeResult(
                    landmarks != null &&
                            !landmarks.isEmpty(),
                    true,
                    false
            );
        }

        boolean bodyVisible =
                landmarks != null &&
                        !landmarks.isEmpty();

        boolean goodForm = false;

        // -------------------------------------
        // VALIDATE FIVE LANDMARKS
        // -------------------------------------

        if (hasRequiredLandmarks(landmarks)) {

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

            // ---------------------------------
            // BODY ALIGNMENT
            // Shoulder - Hip - Knee
            // ---------------------------------

            double bodyAngle =
                    PoseMath.calculateAngle(
                            shoulder,
                            hip,
                            knee
                    );

            // ---------------------------------
            // FOREARM POSITION
            // Shoulder - Elbow - Wrist
            // ---------------------------------

            double elbowAngle =
                    PoseMath.calculateAngle(
                            shoulder,
                            elbow,
                            wrist
                    );

            // ---------------------------------
            // SHOULDER POSITION
            // Elbow - Shoulder - Hip
            // ---------------------------------

            double shoulderAngle =
                    PoseMath.calculateAngle(
                            elbow,
                            shoulder,
                            hip
                    );

            // ---------------------------------
            // CORRECT PLANK POSITION
            // ---------------------------------

            goodForm =
                    Double.isFinite(bodyAngle) &&
                            Double.isFinite(elbowAngle) &&
                            Double.isFinite(shoulderAngle) &&

                            bodyAngle >= MIN_BODY_ANGLE &&

                            elbowAngle >= MIN_ELBOW_ANGLE &&
                            elbowAngle <= MAX_ELBOW_ANGLE &&

                            shoulderAngle >=
                                    MIN_SHOULDER_ANGLE &&
                            shoulderAngle <=
                                    MAX_SHOULDER_ANGLE;

            // ---------------------------------
            // DEBUG LOGGING
            // ---------------------------------

            if (now - lastDebugAt >=
                    DEBUG_INTERVAL_MS) {

                lastDebugAt = now;

                Log.d(
                        TAG,
                        String.format(
                                Locale.US,
                                "body=%.1f elbow=%.1f " +
                                        "shoulder=%.1f good=%b " +
                                        "running=%b time=%d/%d",
                                bodyAngle,
                                elbowAngle,
                                shoulderAngle,
                                goodForm,
                                running,
                                elapsedValidMs / 1000L,
                                TARGET_SECONDS
                        )
                );
            }
        }

        // -----------------------------------------
        // INVALID POSITION OR TRACKING LOST
        // -----------------------------------------

        if (!goodForm) {

            if (running) {
                Log.i(TAG, "PLANK_PAUSED");
            }

            // Stop immediately.
            running = false;

            // Reset only the stability timer.
            validSince = 0;
            lastFrameAt = 0;

            // Keep elapsedValidMs unchanged.
            return makeResult(
                    bodyVisible,
                    false,
                    false
            );
        }

        // -----------------------------------------
        // INITIAL START / RESUME
        // -----------------------------------------

        if (!running) {

            if (validSince == 0) {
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

                validSince = 0;
            }

            // The initial confirmation period
            // does not earn plank time.
            lastFrameAt = now;

            return makeResult(
                    true,
                    true,
                    startedNow
            );
        }

        // -----------------------------------------
        // COUNT VALID HOLDING TIME
        // -----------------------------------------

        long delta = now - lastFrameAt;

        if (delta > 0) {

            // Never count an unexpectedly large
            // gap between camera frames.
            elapsedValidMs += Math.min(
                    delta,
                    MAX_FRAME_DELTA_MS
            );
        }

        lastFrameAt = now;

        // -----------------------------------------
        // CHECK COMPLETION
        // -----------------------------------------

        if (!unlimitedMode && elapsedValidMs >= TARGET_MS) {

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

    // -----------------------------------------
    // LANDMARK VALIDATION
    // -----------------------------------------

    private boolean hasRequiredLandmarks(
            List<NormalizedLandmark> landmarks) {

        if (landmarks == null ||
                landmarks.size() <= 25) {

            return false;
        }

        for (int index : REQUIRED_LANDMARKS) {

            NormalizedLandmark point =
                    landmarks.get(index);

            if (!Float.isFinite(point.x()) ||
                    !Float.isFinite(point.y())) {

                return false;
            }

            // Allow a little edge tolerance.
            if (point.x() < -0.05f ||
                    point.x() > 1.05f ||
                    point.y() < -0.05f ||
                    point.y() > 1.05f) {

                return false;
            }
        }

        return true;
    }

    // -----------------------------------------
    // RETURN CURRENT RESULT
    // -----------------------------------------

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

    // -----------------------------------------
    // RESET PLANK
    // -----------------------------------------

    public void reset() {

        elapsedValidMs = 0;

        validSince = 0;
        lastFrameAt = 0;
        lastDebugAt = 0;

        running = false;
        everStarted = false;
        completed = false;

        Log.i(TAG, "PLANK_RESET");
    }
}
