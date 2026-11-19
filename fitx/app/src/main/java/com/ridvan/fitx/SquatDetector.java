
package com.ridvan.fitx;

import android.os.SystemClock;
import android.util.Log;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;

import java.util.List;
import java.util.Locale;

public class SquatDetector {

    private static final String TAG = "FitXSquat";

    public static final int SQUAT_LIMIT = 5;
    private boolean unlimitedMode = false;

    public void setUnlimitedMode(boolean enabled) {
        unlimitedMode = enabled;
    }

    private static final double STANDING_ANGLE = 160;
    private static final double SQUAT_ANGLE = 110;
    private static final double HIP_DEPTH_RATIO = 0.15;
    private static final double MIN_BODY_HEIGHT = 0.30;

    private static final int DOWN_FRAMES_REQUIRED = 5;
    private static final int UP_FRAMES_REQUIRED = 3;

    private static final long STANDING_HOLD_MS = 300;
    private static final long MIN_REP_MS = 600;
    private static final long MAX_REP_MS = 12000;
    private static final long DEBUG_INTERVAL_MS = 500;

    private int repCount = 0;
    private int downFrames = 0;
    private int upFrames = 0;

    private boolean squatDown = false;
    private boolean standingSaved = false;

    private double standingHipToAnkle = 0;
    private double bodyHeight = 0;

    // Direction from shoulders to ankles at standing.
    private double downX = 0;
    private double downY = 1;

    private long standingSince = 0;
    private long movementStartedAt = 0;
    private long lastDebugAt = 0;

    public ExerciseResult detect(
            List<NormalizedLandmark> landmarks) {

        if (!unlimitedMode && repCount >= SQUAT_LIMIT) {
            return new ExerciseResult(
                    repCount, true, false, true
            );
        }

        if (landmarks == null ||
                landmarks.size() <= 28) {

            onTrackingLost();

            return new ExerciseResult(
                    repCount, false, false, false
            );
        }

        long now = SystemClock.elapsedRealtime();

        NormalizedLandmark rightHip = landmarks.get(24);
        NormalizedLandmark rightKnee = landmarks.get(26);
        NormalizedLandmark rightAnkle = landmarks.get(28);

        NormalizedLandmark leftHip = landmarks.get(23);
        NormalizedLandmark leftKnee = landmarks.get(25);
        NormalizedLandmark leftAnkle = landmarks.get(27);

        NormalizedLandmark rightShoulder = landmarks.get(12);
        NormalizedLandmark leftShoulder = landmarks.get(11);

        double rightAngle = PoseMath.calculateAngle(
                rightHip, rightKnee, rightAnkle
        );

        double leftAngle = PoseMath.calculateAngle(
                leftHip, leftKnee, leftAnkle
        );

        double shoulderX =
                (rightShoulder.x() + leftShoulder.x()) / 2.0;

        double shoulderY =
                (rightShoulder.y() + leftShoulder.y()) / 2.0;

        double hipX =
                (rightHip.x() + leftHip.x()) / 2.0;

        double hipY =
                (rightHip.y() + leftHip.y()) / 2.0;

        double ankleX =
                (rightAnkle.x() + leftAnkle.x()) / 2.0;

        double ankleY =
                (rightAnkle.y() + leftAnkle.y()) / 2.0;

        // Rotation-independent standing body length.
        double currentHeight = Math.hypot(
                ankleX - shoulderX,
                ankleY - shoulderY
        );

        if (!Double.isFinite(rightAngle) ||
                !Double.isFinite(leftAngle) ||
                !Double.isFinite(currentHeight) ||
                !Double.isFinite(hipX) ||
                !Double.isFinite(hipY) ||
                currentHeight < 0.05) {

            onTrackingLost();

            return new ExerciseResult(
                    repCount, false, false, false
            );
        }

        boolean standingCorrect =
                rightAngle > STANDING_ANGLE &&
                        leftAngle > STANDING_ANGLE &&
                        currentHeight > MIN_BODY_HEIGHT;

        // -----------------------------------------
        // INITIAL STANDING CALIBRATION
        // -----------------------------------------

        if (!standingSaved) {

            if (standingCorrect) {

                if (standingSince == 0) {
                    standingSince = now;
                }

                if (now - standingSince >=
                        STANDING_HOLD_MS) {

                    downX =
                            (ankleX - shoulderX) /
                                    currentHeight;

                    downY =
                            (ankleY - shoulderY) /
                                    currentHeight;

                    bodyHeight = currentHeight;

                    standingHipToAnkle =
                            hipToAnkleDistance(
                                    hipX, hipY,
                                    ankleX, ankleY
                            );

                    standingSaved = true;

                    Log.i(TAG, "STANDING_CONFIRMED");
                }

            } else {
                standingSince = 0;
            }

            logStatus(
                    now,
                    rightAngle,
                    leftAngle,
                    0,
                    0,
                    standingCorrect,
                    false
            );

            return new ExerciseResult(
                    repCount,
                    standingCorrect,
                    false,
                    false
            );
        }

        // -----------------------------------------
        // HIP DESCENT RELATIVE TO THE ANKLES
        //
        // This avoids assuming that raw y is always
        // the vertical screen direction.
        // -----------------------------------------

        double currentHipToAnkle =
                hipToAnkleDistance(
                        hipX, hipY,
                        ankleX, ankleY
                );

        double hipMovement =
                standingHipToAnkle -
                        currentHipToAnkle;

        double requiredDepth =
                bodyHeight * HIP_DEPTH_RATIO;

        // Original working knee thresholds.
        boolean squatCorrect =
                rightAngle < SQUAT_ANGLE &&
                        leftAngle < SQUAT_ANGLE &&
                        hipMovement > requiredDepth;

        // Display green during plausible squat
        // movement, not just at the endpoints.
        boolean plausibleMovement =
                rightAngle >= 65 &&
                        rightAngle <= 180 &&
                        leftAngle >= 65 &&
                        leftAngle <= 180 &&
                        hipMovement >= -bodyHeight * 0.06 &&
                        hipMovement <= bodyHeight * 0.70;

        boolean correctForm =
                standingCorrect ||
                        squatCorrect ||
                        plausibleMovement;

        // -----------------------------------------
        // MOVEMENT START
        // -----------------------------------------

        if (movementStartedAt == 0 &&
                !standingCorrect &&
                rightAngle < 155 &&
                leftAngle < 155 &&
                hipMovement > bodyHeight * 0.04) {

            movementStartedAt = now;

            Log.d(TAG, "MOVEMENT_STARTED");
        }

        // -----------------------------------------
        // ORIGINAL FIVE-FRAME BOTTOM CONFIRMATION
        // -----------------------------------------

        if (squatCorrect && movementStartedAt > 0) {

            downFrames++;

            if (downFrames >= DOWN_FRAMES_REQUIRED &&
                    !squatDown) {

                squatDown = true;

                Log.i(TAG, "SQUAT_DOWN_CONFIRMED");
            }

        } else {
            downFrames = 0;
        }

        boolean newRep = false;

        // -----------------------------------------
        // RETURN TO STANDING
        // -----------------------------------------

        if (squatDown && standingCorrect) {

            upFrames++;

            if (upFrames >= UP_FRAMES_REQUIRED) {

                long duration =
                        now - movementStartedAt;

                if (movementStartedAt > 0 &&
                        duration >= MIN_REP_MS &&
                        duration <= MAX_REP_MS) {

                    repCount++;
                    newRep = true;

                    Log.i(
                            TAG,
                            "REP_COUNTED count=" + repCount
                    );

                    // Refresh the reference from this
                    // completed standing position.
                    currentHeight = Math.hypot(
                            ankleX - shoulderX,
                            ankleY - shoulderY
                    );

                    downX =
                            (ankleX - shoulderX) /
                                    currentHeight;

                    downY =
                            (ankleY - shoulderY) /
                                    currentHeight;

                    bodyHeight = currentHeight;

                    standingHipToAnkle =
                            hipToAnkleDistance(
                                    hipX, hipY,
                                    ankleX, ankleY
                            );

                    squatDown = false;
                    downFrames = 0;
                    upFrames = 0;
                    movementStartedAt = 0;

                } else {

                    Log.w(
                            TAG,
                            "REP_REJECTED duration=" +
                                    duration
                    );

                    resetIncompleteSquat();
                }
            }

        } else {
            upFrames = 0;
        }

        if (movementStartedAt > 0 &&
                now - movementStartedAt >
                        MAX_REP_MS) {

            Log.w(TAG, "REP_TIMEOUT");

            resetIncompleteSquat();
        }

        logStatus(
                now,
                rightAngle,
                leftAngle,
                hipMovement,
                requiredDepth,
                standingCorrect,
                squatCorrect
        );

        return new ExerciseResult(
                repCount,
                correctForm,
                newRep,
                !unlimitedMode && repCount >= SQUAT_LIMIT
        );
    }

    private double hipToAnkleDistance(
            double hipX,
            double hipY,
            double ankleX,
            double ankleY) {

        return (ankleX - hipX) * downX +
                (ankleY - hipY) * downY;
    }

    // -----------------------------------------
    // DEBUG INFORMATION
    // -----------------------------------------

    private void logStatus(
            long now,
            double rightAngle,
            double leftAngle,
            double hipMovement,
            double requiredDepth,
            boolean standingCorrect,
            boolean squatCorrect) {

        if (now - lastDebugAt < DEBUG_INTERVAL_MS) {
            return;
        }

        lastDebugAt = now;

        Log.d(
                TAG,
                String.format(
                        Locale.US,
                        "reps=%d/%d right=%.1f left=%.1f " +
                                "hip=%.3f depth=%.3f " +
                                "standing=%b squat=%b " +
                                "downFrames=%d upFrames=%d armed=%b",
                        repCount,
                        SQUAT_LIMIT,
                        rightAngle,
                        leftAngle,
                        hipMovement,
                        requiredDepth,
                        standingCorrect,
                        squatCorrect,
                        downFrames,
                        upFrames,
                        standingSaved
                )
        );
    }

    public boolean isReady() {
        return standingSaved;
    }

    public int getReps() {
        return repCount;
    }

    // Preserve completed repetitions.
    public void onTrackingLost() {
        resetIncompleteSquat();
    }

    private void resetIncompleteSquat() {

        squatDown = false;
        downFrames = 0;
        upFrames = 0;

        standingSaved = false;
        standingSince = 0;

        standingHipToAnkle = 0;
        bodyHeight = 0;

        downX = 0;
        downY = 1;

        movementStartedAt = 0;
    }

    public void reset() {

        repCount = 0;
        lastDebugAt = 0;

        resetIncompleteSquat();

        Log.i(TAG, "SQUAT_DETECTOR_RESET");
    }
}
