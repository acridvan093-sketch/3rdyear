package com.ridvan.fitx;

import android.util.Log;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;
import java.util.Locale;

public class PushUpDetector {

    private static final String TAG = "FitXPushUp";

    public static final int TARGET_REPS = 5;

    private static final long INITIAL_HOLD_MS = 2000L;
    private static final long RECOVERY_HOLD_MS = 1000L;

    private static final long TRACKING_GRACE_MS = 450L;
    private static final long BAD_FORM_GRACE_MS = 650L;
    private static final long MOVEMENT_FORM_GRACE_MS = 1200L;

    private static final long PHASE_HOLD_MS = 120L;
    private static final long MIN_REP_MS = 650L;
    private static final long MAX_REP_MS = 5000L;
    private static final long MAX_DESCENT_MS = 6000L;

    private static final long DEBUG_INTERVAL_MS = 500L;

    private static final double ARM_EMA_ALPHA = 0.35;
    private static final double LEG_EMA_ALPHA = 0.20;

    // Arm movement thresholds.

    private static final double TOP_ANGLE = 150.0;
    private static final double BOTTOM_ANGLE = 120.0;
    private static final double MIN_DEPTH_RATIO = 0.10;

    // Body alignment thresholds.

    private static final double MIN_HIP_ANGLE = 150.0;

    private static final double STANDARD_MIN_KNEE = 160.0;

    private static final double KNEE_PUSHUP_MIN_KNEE = 70.0;
    private static final double KNEE_PUSHUP_MAX_KNEE = 135.0;

    private static final double STANDARD_SIDE_RATIO = 0.90;
    private static final double KNEE_SIDE_RATIO = 0.60;

    // Six anatomical left-side landmarks.
    // Shoulder, elbow, wrist, hip, knee, ankle.

    private static final int[] JOINTS = {
            11, 13, 15, 23, 25, 27
    };

    private final boolean kneeMode;

    private boolean unlimitedMode = false;

    public enum State {
        POSITIONING,
        READY,
        DESCENDING,
        BOTTOM,
        PAUSED,
        COMPLETE
    }

    public static class Result {

        public final State state;
        public final int reps;
        public final boolean green;
        public final boolean newRep;
        public final boolean becameReady;
        public final boolean paused;
        public final boolean completed;

        Result(
                State state,
                int reps,
                boolean green,
                boolean newRep,
                boolean becameReady,
                boolean paused,
                boolean completed) {

            this.state = state;
            this.reps = reps;
            this.green = green;
            this.newRep = newRep;
            this.becameReady = becameReady;
            this.paused = paused;
            this.completed = completed;
        }
    }

    private State state = State.POSITIONING;

    private int reps = 0;

    private final double[][] smooth =
            new double[JOINTS.length][2];

    private boolean smoothingReady = false;

    private boolean currentFormValid = false;

    private long validSince = 0L;
    private long trackingLostSince = 0L;
    private long badFormSince = 0L;
    private long phaseSince = 0L;
    private long repStartedAt = 0L;

    private double topShoulderY = 0.0;
    private double torsoLength = 0.0;
    private double maximumDrop = 0.0;
    private double minimumElbow = 180.0;
    private double downwardSign = 1.0;

    private boolean downConfirmed = false;

    private long lastDebugAt = 0L;

    // =====================================
    // CONSTRUCTORS
    // =====================================

    public PushUpDetector() {
        this(false);
    }

    protected PushUpDetector(boolean kneeMode) {
        this.kneeMode = kneeMode;
    }

    public void setUnlimitedMode(boolean enabled) {
        unlimitedMode = enabled;
    }

    // =====================================
    // MAIN DETECTION
    // =====================================

    public Result update(
            List<NormalizedLandmark> landmarks,
            long now) {

        boolean newRep = false;
        boolean justPaused = false;
        boolean justCompleted = false;

        if (state == State.COMPLETE) {
            return makeResult(false, false, false, false);
        }

        // =================================
        // TRACKING VALIDATION
        // =================================

        if (!hasValidLandmarks(landmarks)) {

            currentFormValid = false;

            validSince = 0L;
            phaseSince = 0L;

            if (trackingLostSince == 0L) {
                trackingLostSince = now;
            }

            if (now - trackingLostSince >=
                    TRACKING_GRACE_MS) {

                if (state != State.POSITIONING &&
                        state != State.PAUSED) {

                    pause();
                    justPaused = true;
                }

                smoothingReady = false;
            }

            return makeResult(
                    false, false, justPaused, false
            );
        }

        trackingLostSince = 0L;

        updateSmoothing(landmarks);

        double[] shoulder = smooth[0];
        double[] elbow = smooth[1];
        double[] wrist = smooth[2];
        double[] hip = smooth[3];
        double[] knee = smooth[4];
        double[] ankle = smooth[5];

        // =================================
        // GEOMETRY
        // =================================

        double elbowAngle =
                angle(shoulder, elbow, wrist);

        double hipAngle =
                angle(shoulder, hip, knee);

        double kneeAngle =
                angle(hip, knee, ankle);

        double currentTorso =
                distance(shoulder, hip);

        double thighLength =
                distance(hip, knee);

        double lowerLegLength =
                distance(knee, ankle);

        double rawKneeAngle = angle(
                coordinates(landmarks.get(23)),
                coordinates(landmarks.get(25)),
                coordinates(landmarks.get(27))
        );

        // =================================
        // BODY ALIGNMENT
        // =================================

        boolean bodyAligned =
                hipAngle >= MIN_HIP_ANGLE &&
                        currentTorso >= 0.04 &&
                        thighLength >= 0.015 &&
                        lowerLegLength >= 0.015;

        // A knee push-up requires bent knees.
        // A standard push-up requires straight legs.

        boolean kneeAligned;

        if (kneeMode) {

            kneeAligned =
                    kneeAngle >= KNEE_PUSHUP_MIN_KNEE &&
                            kneeAngle <= KNEE_PUSHUP_MAX_KNEE &&

                            rawKneeAngle >= 60.0 &&
                            rawKneeAngle <= 145.0;

        } else {

            kneeAligned =
                    kneeAngle >= STANDARD_MIN_KNEE &&
                            rawKneeAngle >= 150.0;
        }

        // =================================
        // BODY INCLINATION
        // =================================

        double sideRatio =
                kneeMode
                        ? KNEE_SIDE_RATIO
                        : STANDARD_SIDE_RATIO;

        boolean sideView =
                Math.abs(hip[0] - shoulder[0]) >=
                        Math.abs(hip[1] - shoulder[1])
                                * sideRatio;

        // Wrist should remain beneath the
        // upper body rather than far away.

        boolean wristAligned =
                Math.abs(wrist[0] - shoulder[0]) <
                        currentTorso * 1.35 &&

                        Math.abs(wrist[1] - shoulder[1]) >
                                currentTorso * 0.14;

        // Direction from shoulder toward floor.
        // Preserves the existing landscape logic.

        double floorDirection =
                wrist[1] >= shoulder[1] ? 1.0 : -1.0;

        // For a standard push-up, the ankle should
        // be closer to the floor than the knee.
        //
        // For a bent-knee push-up, the knee should
        // be closer to the floor than the ankle.

        double kneeToAnkleVertical =
                floorDirection *
                        (ankle[1] - knee[1]);

        boolean legPositionValid;

        if (kneeMode) {

            legPositionValid =
                    kneeToAnkleVertical <=
                            currentTorso * 0.05;

        } else {

            legPositionValid =
                    kneeToAnkleVertical >=
                            -currentTorso * 0.10;
        }

        boolean basicForm =
                bodyAligned &&
                        kneeAligned &&
                        sideView &&
                        wristAligned &&
                        legPositionValid;

        boolean atTop =
                basicForm &&
                        elbowAngle >= TOP_ANGLE;

        currentFormValid = basicForm;

        debug(
                now,
                elbowAngle,
                hipAngle,
                kneeAngle,
                basicForm,
                kneeAligned,
                legPositionValid
        );

        // =================================
        // INITIAL POSITION / RECOVERY
        // =================================

        if (state == State.POSITIONING ||
                state == State.PAUSED) {

            boolean becameReady = false;

            if (atTop) {

                if (validSince == 0L) {
                    validSince = now;
                }

                long required =
                        state == State.PAUSED
                                ? RECOVERY_HOLD_MS
                                : INITIAL_HOLD_MS;

                if (now - validSince >= required) {

                    captureTop(
                            shoulder,
                            wrist,
                            currentTorso
                    );

                    state = State.READY;

                    becameReady = true;

                    validSince = 0L;
                    badFormSince = 0L;

                    Log.i(
                            TAG,
                            "READY kneeMode=" + kneeMode
                    );
                }

            } else {
                validSince = 0L;
            }

            return makeResult(
                    false, becameReady, false, false
            );
        }

        // =================================
        // INCORRECT EXERCISE VARIATION
        // =================================

        // Do not allow a user to change from
        // knee push-ups to standard push-ups
        // halfway through a repetition.

        if (!kneeAligned || !legPositionValid) {

            pause();

            return makeResult(
                    false, false, true, false
            );
        }

        // =================================
        // FORM GRACE PERIOD
        // =================================

        if (!basicForm) {

            phaseSince = 0L;

            if (badFormSince == 0L) {
                badFormSince = now;
            }

            long allowedBadForm =
                    state == State.DESCENDING ||
                            state == State.BOTTOM

                            ? MOVEMENT_FORM_GRACE_MS
                            : BAD_FORM_GRACE_MS;

            if (now - badFormSince >= allowedBadForm) {

                pause();

                return makeResult(
                        false, false, true, false
                );
            }

            return makeResult(
                    false, false, false, false
            );
        }

        badFormSince = 0L;

        // =================================
        // READY - DESCENT
        // =================================

        if (state == State.READY) {

            double shoulderDrop =
                    downwardSign *
                            (shoulder[1] - topShoulderY);

            if (elbowAngle < 140.0 &&

                    shoulderDrop >
                            torsoLength *
                                    MIN_DEPTH_RATIO * 0.4) {

                if (phaseSince == 0L) {
                    phaseSince = now;
                }

                if (now - phaseSince >=
                        PHASE_HOLD_MS) {

                    state = State.DESCENDING;

                    repStartedAt = now;

                    maximumDrop = shoulderDrop;

                    minimumElbow = elbowAngle;

                    downConfirmed = false;

                    phaseSince = 0L;
                }

            } else {

                phaseSince = 0L;

                if (atTop) {

                    topShoulderY =
                            topShoulderY * 0.95 +
                                    shoulder[1] * 0.05;
                }
            }
        }

        // =================================
        // DESCENDING - CHECK DEPTH
        // =================================

        else if (state == State.DESCENDING) {

            double depth =
                    downwardSign *
                            (shoulder[1] - topShoulderY);

            maximumDrop =
                    Math.max(maximumDrop, depth);

            minimumElbow =
                    Math.min(minimumElbow, elbowAngle);

            if (minimumElbow <= BOTTOM_ANGLE &&

                    maximumDrop >=
                            torsoLength * MIN_DEPTH_RATIO) {

                state = State.BOTTOM;

                phaseSince = 0L;

                downConfirmed = true;
            }

            if (state == State.DESCENDING &&

                    now - repStartedAt >
                            MAX_DESCENT_MS) {

                pause();

                justPaused = true;
            }
        }

        // =================================
        // BOTTOM - RETURN TO TOP
        // =================================

        else if (state == State.BOTTOM) {

            if (atTop && downConfirmed) {

                if (phaseSince == 0L) {
                    phaseSince = now;
                }

                long duration =
                        now - repStartedAt;

                if (now - phaseSince >= PHASE_HOLD_MS &&

                        duration >= MIN_REP_MS &&

                        duration <= MAX_REP_MS) {

                    reps++;

                    newRep = true;

                    Log.i(
                            TAG,
                            "REP_COUNTED kneeMode=" +
                                    kneeMode +
                                    " reps=" + reps
                    );

                    captureTop(
                            shoulder,
                            wrist,
                            currentTorso
                    );

                    if (!unlimitedMode &&
                            reps >= TARGET_REPS) {

                        state = State.COMPLETE;

                        justCompleted = true;

                    } else {

                        state = State.READY;
                    }
                }

            } else {

                phaseSince = 0L;
            }

            if (state == State.BOTTOM &&

                    now - repStartedAt >
                            MAX_REP_MS) {

                pause();

                justPaused = true;
            }
        }

        return makeResult(
                newRep,
                false,
                justPaused,
                justCompleted
        );
    }

    // =====================================
    // RESULT
    // =====================================

    private Result makeResult(
            boolean newRep,
            boolean becameReady,
            boolean paused,
            boolean completed) {

        boolean green = currentFormValid &&

                (state == State.READY ||
                        state == State.DESCENDING ||
                        state == State.BOTTOM ||
                        state == State.COMPLETE);

        return new Result(
                state,
                reps,
                green,
                newRep,
                becameReady,
                paused,
                completed
        );
    }

    // =====================================
    // CAPTURE TOP POSITION
    // =====================================

    private void captureTop(
            double[] shoulder,
            double[] wrist,
            double currentTorso) {

        topShoulderY = shoulder[1];

        downwardSign =
                wrist[1] >= shoulder[1]
                        ? 1.0 : -1.0;

        torsoLength = currentTorso;

        maximumDrop = 0.0;
        minimumElbow = 180.0;

        downConfirmed = false;

        phaseSince = 0L;
        repStartedAt = 0L;
    }

    private void pause() {

        state = State.PAUSED;

        currentFormValid = false;

        validSince = 0L;
        phaseSince = 0L;
        repStartedAt = 0L;
        badFormSince = 0L;

        downConfirmed = false;
    }

    // =====================================
    // VALIDATE ALL SIX LANDMARKS
    // =====================================

    private boolean hasValidLandmarks(
            List<NormalizedLandmark> landmarks) {

        if (landmarks == null ||
                landmarks.size() <= 27) {

            return false;
        }

        for (int index : JOINTS) {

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
    // LANDMARK SMOOTHING
    // =====================================

    private void updateSmoothing(
            List<NormalizedLandmark> landmarks) {

        for (int i = 0; i < JOINTS.length; i++) {

            NormalizedLandmark point =
                    landmarks.get(JOINTS[i]);

            double alpha =
                    i >= 3
                            ? LEG_EMA_ALPHA
                            : ARM_EMA_ALPHA;

            if (!smoothingReady) {

                smooth[i][0] = point.x();
                smooth[i][1] = point.y();

            } else {

                smooth[i][0] =
                        alpha * point.x() +
                                (1.0 - alpha) * smooth[i][0];

                smooth[i][1] =
                        alpha * point.y() +
                                (1.0 - alpha) * smooth[i][1];
            }
        }

        smoothingReady = true;
    }

    private double[] coordinates(
            NormalizedLandmark landmark) {

        return new double[]{
                landmark.x(),
                landmark.y()
        };
    }

    // =====================================
    // GEOMETRY HELPERS
    // =====================================

    private double distance(
            double[] a,
            double[] b) {

        return Math.hypot(
                a[0] - b[0],
                a[1] - b[1]
        );
    }

    private double angle(
            double[] a,
            double[] b,
            double[] c) {

        double abx = a[0] - b[0];
        double aby = a[1] - b[1];

        double cbx = c[0] - b[0];
        double cby = c[1] - b[1];

        double denominator =
                Math.hypot(abx, aby) *
                        Math.hypot(cbx, cby);

        if (!Double.isFinite(denominator) ||
                denominator < 0.000001) {

            return 0.0;
        }

        double cosine =
                (abx * cbx + aby * cby) /
                        denominator;

        cosine = Math.max(
                -1.0,
                Math.min(1.0, cosine)
        );

        return Math.toDegrees(
                Math.acos(cosine)
        );
    }

    // =====================================
    // DEBUGGING
    // =====================================

    private void debug(
            long now,
            double elbow,
            double hip,
            double knee,
            boolean goodForm,
            boolean kneeAligned,
            boolean legPositionValid) {

        if (now - lastDebugAt < DEBUG_INTERVAL_MS) {
            return;
        }

        lastDebugAt = now;

        Log.d(
                TAG,
                String.format(
                        Locale.US,

                        "mode=%s state=%s reps=%d " +
                                "elbow=%.1f hip=%.1f knee=%.1f " +
                                "good=%b kneeValid=%b legValid=%b",

                        kneeMode ? "KNEE" : "STANDARD",
                        state,
                        reps,
                        elbow,
                        hip,
                        knee,
                        goodForm,
                        kneeAligned,
                        legPositionValid
                )
        );
    }

    // =====================================
    // ORIENTATION
    // =====================================

    public void pauseForOrientation() {

        if (state != State.POSITIONING &&
                state != State.COMPLETE) {

            pause();
        }

        currentFormValid = false;

        validSince = 0L;

        smoothingReady = false;

        trackingLostSince = 0L;
    }

    // =====================================
    // GETTERS
    // =====================================

    public int getReps() {
        return reps;
    }

    public State getState() {
        return state;
    }

    public boolean isKneeMode() {
        return kneeMode;
    }

    // =====================================
    // RESET
    // =====================================

    public void reset() {

        state = State.POSITIONING;

        reps = 0;

        smoothingReady = false;
        currentFormValid = false;

        validSince = 0L;
        trackingLostSince = 0L;
        badFormSince = 0L;
        phaseSince = 0L;
        repStartedAt = 0L;

        topShoulderY = 0.0;
        torsoLength = 0.0;
        maximumDrop = 0.0;
        minimumElbow = 180.0;
        downwardSign = 1.0;

        downConfirmed = false;

        lastDebugAt = 0L;
    }
}