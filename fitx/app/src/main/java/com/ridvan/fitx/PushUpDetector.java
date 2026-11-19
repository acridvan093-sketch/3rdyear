package com.ridvan.fitx;

import android.util.Log;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;
import java.util.Locale;

public class PushUpDetector {

    private static final String TAG = "FitXPushUp";

    public static final int TARGET_REPS = 5;
    private boolean unlimitedMode = false;

    public void setUnlimitedMode(boolean enabled) {
        unlimitedMode = enabled;
    }

    // Position confirmation
    private static final long INITIAL_HOLD_MS = 2000;
    private static final long RECOVERY_HOLD_MS = 1000;

    // Tracking and form tolerance
    private static final long TRACKING_GRACE_MS = 450;
    private static final long BAD_FORM_GRACE_MS = 650;
    private static final long MOVEMENT_FORM_GRACE_MS = 1200;

    // Repetition timing
    private static final long PHASE_HOLD_MS = 120;
    private static final long MIN_REP_MS = 650;
    private static final long MAX_REP_MS = 5000;
    private static final long MAX_DESCENT_MS = 6000;

    private static final long DEBUG_INTERVAL_MS = 500;

    // Smoothing
    private static final double ARM_EMA_ALPHA = 0.35;
    private static final double HIP_KNEE_EMA_ALPHA = 0.20;

    // Updated thresholds
    private static final double TOP_ANGLE = 150;
    private static final double BOTTOM_ANGLE = 120;
    private static final double BODY_ANGLE = 140;

    private static final double MIN_DEPTH_RATIO = 0.10;

    // Left shoulder, elbow, wrist, hip, knee
    private static final int[] JOINTS = {
            11, 13, 15, 23, 25
    };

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
            new double[5][2];

    private boolean smoothingReady = false;

    private long validSince = 0;
    private long trackingLostSince = 0;
    private long badFormSince = 0;
    private long phaseSince = 0;
    private long repStartedAt = 0;

    private double topShoulderY = 0;
    private double torsoLength = 0;
    private double maximumDrop = 0;
    private double minimumElbow = 180;
    private double downwardSign = 1;

    private boolean downConfirmed = false;

    private long lastDebugAt = 0;
    private String lastDebugReason = "";

    // ---------------------------------------------
    // MAIN DETECTION
    // ---------------------------------------------

    public Result update(
            List<NormalizedLandmark> landmarks,
            long now) {

        boolean newRep = false;
        boolean becameReady = false;
        boolean justPaused = false;
        boolean justCompleted = false;

        if (state == State.COMPLETE) {
            return makeResult(
                    false, false, false, false
            );
        }

        // -----------------------------------------
        // TRACKING CHECK
        // -----------------------------------------

        String trackingProblem =
                landmarkProblem(landmarks);

        if (trackingProblem != null) {

            debug(
                    now,
                    "TRACKING",
                    trackingProblem,
                    true
            );

            if (trackingLostSince == 0) {
                trackingLostSince = now;
            }

            if (now - trackingLostSince >=
                    TRACKING_GRACE_MS) {

                if (state != State.POSITIONING &&
                        state != State.PAUSED) {

                    pause();
                    justPaused = true;

                } else {
                    validSince = 0;
                }

                smoothingReady = false;
            }

            return makeResult(
                    false,
                    false,
                    justPaused,
                    false
            );
        }

        trackingLostSince = 0;

        updateSmoothing(landmarks);

        double[] shoulder = smooth[0];
        double[] elbow = smooth[1];
        double[] wrist = smooth[2];
        double[] hip = smooth[3];
        double[] knee = smooth[4];

        double elbowAngle =
                angle(shoulder, elbow, wrist);

        double hipAngle =
                angle(shoulder, hip, knee);

        double currentTorso =
                distance(shoulder, hip);

        // -----------------------------------------
        // LANDSCAPE POSTURE CHECKS
        // -----------------------------------------

        // Allows a little extra bend around the hip.
        boolean bodyAligned =
                hipAngle >= BODY_ANGLE &&
                        currentTorso >= 0.04;

        // Body should extend mostly horizontally.
        boolean sideView =
                Math.abs(hip[0] - shoulder[0]) >=
                        Math.abs(hip[1] - shoulder[1]) * 0.90;

        // Wrist should remain reasonably aligned
        // with the shoulder during push-ups.
        boolean wristAligned =
                Math.abs(wrist[0] - shoulder[0]) <
                        currentTorso * 1.35 &&
                        Math.abs(wrist[1] - shoulder[1]) >
                                currentTorso * 0.14;

        boolean basicForm =
                bodyAligned &&
                        sideView &&
                        wristAligned;

        // More forgiving arm extension.
        boolean atTop =
                basicForm &&
                        elbowAngle >= TOP_ANGLE;

        boolean atBottom =
                basicForm &&
                        elbowAngle <= BOTTOM_ANGLE;

        String failure =
                !bodyAligned ? "BODY_ALIGNMENT" :
                        !sideView ? "SIDE_VIEW" :
                        !wristAligned ? "WRIST_ALIGNMENT" :
                        elbowAngle < TOP_ANGLE ?
                        "ELBOW_NOT_STRAIGHT" : "NONE";

        long holdElapsed =
                validSince == 0
                        ? 0
                        : now - validSince;

        long holdRequired =
                state == State.PAUSED
                        ? RECOVERY_HOLD_MS
                        : INITIAL_HOLD_MS;

        debug(
                now,
                "POSTURE",
                String.format(
                        Locale.US,
                        "state=%s reps=%d elbow=%.1f " +
                                "hip=%.1f torso=%.3f " +
                                "body=%b side=%b wrist=%b " +
                                "top=%b bottom=%b " +
                                "hold=%d/%dms reason=%s",
                        state,
                        reps,
                        elbowAngle,
                        hipAngle,
                        currentTorso,
                        bodyAligned,
                        sideView,
                        wristAligned,
                        atTop,
                        atBottom,
                        holdElapsed,
                        holdRequired,
                        failure
                ),
                false
        );

        // -----------------------------------------
        // INITIAL POSITION / RECOVERY
        // -----------------------------------------

        if (state == State.POSITIONING ||
                state == State.PAUSED) {

            if (atTop) {

                if (validSince == 0) {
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

                    validSince = 0;
                    badFormSince = 0;

                    Log.i(
                            TAG,
                            "READY_CONFIRMED reps=" + reps
                    );
                }

            } else {
                validSince = 0;
            }

            return makeResult(
                    false,
                    becameReady,
                    false,
                    false
            );
        }

        // -----------------------------------------
        // FORM GRACE PERIOD
        // -----------------------------------------

        if (!basicForm) {

            if (badFormSince == 0) {
                badFormSince = now;
            }

            long allowedBadForm =
                    (state == State.DESCENDING ||
                            state == State.BOTTOM)
                            ? MOVEMENT_FORM_GRACE_MS
                            : BAD_FORM_GRACE_MS;

            if (now - badFormSince >=
                    allowedBadForm) {

                Log.w(
                        TAG,
                        "FORM_TIMEOUT state=" +
                                state +
                                " reason=" + failure +
                                " hipAngle=" + hipAngle
                );

                pause();

                return makeResult(
                        false, false, true, false
                );
            }

            // Temporarily tolerate noisy landmarks.
            // Do not count the rep during invalid
            // frames, but preserve its phase.
            return makeResult(
                    false, false, false, false
            );
        }

        badFormSince = 0;

        // -----------------------------------------
        // READY - START DESCENDING
        // -----------------------------------------

        if (state == State.READY) {

            double shoulderDrop =
                    downwardSign *
                            (shoulder[1] - topShoulderY);

            if (elbowAngle < 140 &&
                    shoulderDrop >
                            torsoLength *
                                    MIN_DEPTH_RATIO * 0.4) {

                if (phaseSince == 0) {
                    phaseSince = now;
                }

                if (now - phaseSince >=
                        PHASE_HOLD_MS) {

                    state = State.DESCENDING;
                    repStartedAt = now;

                    maximumDrop = 0;
                    minimumElbow = elbowAngle;
                    downConfirmed = false;
                    phaseSince = 0;

                    Log.i(
                            TAG,
                            "DESCENDING_STARTED"
                    );
                }

            } else {

                phaseSince = 0;

                if (atTop) {
                    topShoulderY =
                            topShoulderY * 0.95 +
                                    shoulder[1] * 0.05;
                }
            }
        }

        // -----------------------------------------
        // DESCENDING - DETECT DEPTH
        // -----------------------------------------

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
                phaseSince = 0;
                downConfirmed = true;

                Log.i(
                        TAG,
                        "BOTTOM_CONFIRMED minElbow=" +
                                minimumElbow +
                                " maxDrop=" + maximumDrop
                );
            }

            if (state == State.DESCENDING &&
                    now - repStartedAt >
                            MAX_DESCENT_MS) {

                Log.w(
                        TAG,
                        "DESCENDING_TIMEOUT"
                );

                pause();
                justPaused = true;
            }
        }

        // -----------------------------------------
        // BOTTOM - RETURN TO TOP
        // -----------------------------------------

        else if (state == State.BOTTOM) {

            if (atTop && downConfirmed) {

                if (phaseSince == 0) {
                    phaseSince = now;
                }

                if (now - phaseSince >=
                        PHASE_HOLD_MS &&
                        now - repStartedAt >=
                                MIN_REP_MS &&
                        now - repStartedAt <=
                                MAX_REP_MS) {

                    reps++;
                    newRep = true;

                    Log.i(
                            TAG,
                            "REP_COUNTED reps=" +
                                    reps +
                                    " elbow=" + elbowAngle +
                                    " minElbow=" +
                                    minimumElbow
                    );

                    captureTop(
                            shoulder,
                            wrist,
                            currentTorso
                    );

                    if (!unlimitedMode && reps >= TARGET_REPS) {

                        state = State.COMPLETE;
                        justCompleted = true;

                    } else {

                        state = State.READY;
                    }
                }

            } else {
                phaseSince = 0;
            }

            if (state == State.BOTTOM &&
                    now - repStartedAt >
                            MAX_REP_MS) {

                Log.w(
                        TAG,
                        "BOTTOM_TIMEOUT"
                );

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

    // ---------------------------------------------
    // RESULT
    // ---------------------------------------------

    private Result makeResult(
            boolean newRep,
            boolean becameReady,
            boolean paused,
            boolean completed) {

        boolean green =
                state == State.READY ||
                        state == State.DESCENDING ||
                        state == State.BOTTOM ||
                        state == State.COMPLETE;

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

    // ---------------------------------------------
    // CAPTURE TOP POSITION
    // ---------------------------------------------

    private void captureTop(
            double[] shoulder,
            double[] wrist,
            double currentTorso) {

        topShoulderY = shoulder[1];

        downwardSign =
                wrist[1] >= shoulder[1]
                        ? 1
                        : -1;

        torsoLength = currentTorso;

        maximumDrop = 0;
        minimumElbow = 180;
        downConfirmed = false;
        phaseSince = 0;
        repStartedAt = 0;
    }

    // ---------------------------------------------
    // PAUSE
    // ---------------------------------------------

    private void pause() {

        Log.w(
                TAG,
                "PAUSED previousState=" +
                        state +
                        " reps=" + reps
        );

        state = State.PAUSED;

        validSince = 0;
        phaseSince = 0;
        repStartedAt = 0;
        badFormSince = 0;
        downConfirmed = false;
    }

    // ---------------------------------------------
    // LANDMARK VALIDATION
    // ---------------------------------------------

    private String landmarkProblem(
            List<NormalizedLandmark> landmarks) {

        if (landmarks == null) {
            return "pose=null";
        }

        if (landmarks.size() <= 25) {
            return "landmark_count=" +
                    landmarks.size();
        }

        for (int index : JOINTS) {

            NormalizedLandmark p =
                    landmarks.get(index);

            if (!Float.isFinite(p.x()) ||
                    !Float.isFinite(p.y())) {

                return "joint=" + index +
                        " non_finite_coordinates";
            }

            if (p.x() < 0.02f ||
                    p.x() > 0.98f ||
                    p.y() < 0.02f ||
                    p.y() > 0.98f) {

                return String.format(
                        Locale.US,
                        "joint=%d outside_frame " +
                                "x=%.3f y=%.3f",
                        index,
                        p.x(),
                        p.y()
                );
            }

            if (p.visibility().isPresent() &&
                    p.visibility().get() < 0.50f) {

                return String.format(
                        Locale.US,
                        "joint=%d low_visibility=%.3f",
                        index,
                        p.visibility().get()
                );
            }
        }

        return null;
    }

    // ---------------------------------------------
    // LANDMARK SMOOTHING
    // ---------------------------------------------

    private void updateSmoothing(
            List<NormalizedLandmark> landmarks) {

        for (int i = 0; i < JOINTS.length; i++) {

            NormalizedLandmark p =
                    landmarks.get(JOINTS[i]);

            // Hip and knee get stronger smoothing
            // to reduce brief tracking fluctuations.
            double alpha =
                    i >= 3
                            ? HIP_KNEE_EMA_ALPHA
                            : ARM_EMA_ALPHA;

            if (!smoothingReady) {

                smooth[i][0] = p.x();
                smooth[i][1] = p.y();

            } else {

                smooth[i][0] =
                        alpha * p.x() +
                                (1 - alpha) *
                                        smooth[i][0];

                smooth[i][1] =
                        alpha * p.y() +
                                (1 - alpha) *
                                        smooth[i][1];
            }
        }

        smoothingReady = true;
    }

    // ---------------------------------------------
    // GEOMETRY
    // ---------------------------------------------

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

        if (denominator < 0.000001) {
            return 0;
        }

        double cosine =
                (abx * cbx + aby * cby) /
                        denominator;

        cosine = Math.max(
                -1,
                Math.min(1, cosine)
        );

        return Math.toDegrees(
                Math.acos(cosine)
        );
    }

    // ---------------------------------------------
    // DEBUGGING
    // ---------------------------------------------

    private void debug(
            long now,
            String type,
            String message,
            boolean tracking) {

        String reason =
                tracking ? message : "TRACKING_OK";

        boolean changed =
                !reason.equals(lastDebugReason);

        if (changed ||
                now - lastDebugAt >=
                        DEBUG_INTERVAL_MS) {

            Log.d(
                    TAG,
                    type + " " + message
            );

            lastDebugAt = now;
            lastDebugReason = reason;
        }
    }

    // ---------------------------------------------
    // ORIENTATION PAUSE
    // ---------------------------------------------

    public void pauseForOrientation() {

        if (state != State.POSITIONING &&
                state != State.COMPLETE) {

            pause();
        }

        smoothingReady = false;
        trackingLostSince = 0;
    }

    // ---------------------------------------------
    // GETTERS
    // ---------------------------------------------

    public int getReps() {
        return reps;
    }

    public State getState() {
        return state;
    }

    // ---------------------------------------------
    // RESET
    // ---------------------------------------------

    public void reset() {

        state = State.POSITIONING;
        reps = 0;

        smoothingReady = false;

        validSince = 0;
        trackingLostSince = 0;
        badFormSince = 0;
        phaseSince = 0;
        repStartedAt = 0;

        downConfirmed = false;

        topShoulderY = 0;
        torsoLength = 0;
        maximumDrop = 0;
        minimumElbow = 180;
        downwardSign = 1;

        lastDebugAt = 0;
        lastDebugReason = "";
    }
}
