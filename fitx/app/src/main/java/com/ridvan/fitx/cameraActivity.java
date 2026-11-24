package com.ridvan.fitx;

import android.Manifest;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class cameraActivity extends AppCompatActivity {

    // =====================================
    // WORKOUT CALORIE AND TIME TRACKING
    // =====================================

    private final WorkoutMetrics workoutMetrics =
            new WorkoutMetrics();

    private static final String TAG = "FitXCamera";

    private static final int CAMERA_PERMISSION = 101;

    private static final long SQUAT_READY_DELAY = 1500;
    private static final long TRACKING_GRACE_MS = 700;

    private static final long BAD_FORM_HOLD_MS = 1500L;
    private static final long BAD_FORM_COOLDOWN_MS = 5000L;

    private static final int PUSH_UP_LIMIT = 5;

    private static final int[] SQUAT_LANDMARKS = {
            11, 12, 23, 24, 25, 26, 27, 28
    };

    // =====================================
    // REST TIMER SETTINGS
    // =====================================

    private long restTotalMs =
            FitXPreferences.DEFAULT_REST_SECONDS * 1000L;

    private static final long REST_MANDATORY_MS =
            FitXPreferences.MINIMUM_REST_SECONDS * 1000L;

    private static final long REST_TICK_MS = 100L;

    // =====================================
    // CAMERA
    // =====================================

    private PoseLandmarker posemarker;
    private ExecutorService cameraExecutor;

    private Preview cameraPreview;
    private ImageAnalysis cameraAnalysis;

    private TextView bodyStatus;
    private TextView repCounter;

    private SkeletonOverlayView skeletonOverlay;

    private VoiceAssistant voiceAssistant;

    // =====================================
    // BAD-FORM VOICE STATE
    // =====================================

    private ExerciseStage warningStage = null;

    private long badFormSince = 0L;
    private long lastBadFormSpokenAt = 0L;

    private boolean plankHasStarted = false;

    // =====================================
    // REST UI
    // =====================================

    private View restPanel;

    private TextView restCountdown;
    private TextView restHint;

    private ProgressBar restProgress;

    private Button skipRestButton;

    // =====================================
    // COMPLETION UI
    // =====================================

    private View completionPanel;

    private TextView completionXp;
    private TextView completionXpCaption;

    private Button returnHomeButton;

    private boolean completionCardShown = false;

    // =====================================
    // EXERCISE DETECTORS
    // =====================================

    private final SquatDetector squatDetector =
            new SquatDetector();

    private final PushUpDetector pushUpDetector =
            new PushUpDetector();

    private final PlankDetector plankDetector =
            new PlankDetector();

    private ExerciseStage workoutStage =
            ExerciseStage.SQUAT;

    // =====================================
    // SQUAT SESSION STATE
    // =====================================

    private long squatReadySince = 0;
    private long squatMissingSince = 0;

    private boolean squatSessionReady = false;
    private boolean squatLossConfirmed = false;

    // =====================================
    // AUTOMATIC ORIENTATION STATE
    // =====================================

    private boolean waitingForLandscape = false;

    private boolean landscapeTransitionDone = false;

    private boolean landscapeLockRequested = false;

    // =====================================
    // REST STATE
    // =====================================

    private final Handler restHandler =
            new Handler(Looper.getMainLooper());

    private long restStartedAt = 0;

    private ExerciseStage nextStageAfterRest = null;

    private final Runnable restTicker =
            new Runnable() {

                @Override
                public void run() {

                    if (workoutStage != ExerciseStage.REST) {
                        return;
                    }

                    long elapsed =
                            SystemClock.elapsedRealtime()
                                    - restStartedAt;

                    updateRestUi(elapsed);

                    if (elapsed >= restTotalMs) {

                        finishRest(false);

                    } else {

                        restHandler.postDelayed(
                                this,
                                REST_TICK_MS
                        );
                    }
                }
            };

    // =====================================
    // ACTIVITY INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(),
                false
        );

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(
                        getWindow(),
                        getWindow().getDecorView()
                );

        controller.hide(
                WindowInsetsCompat.Type.systemBars()
        );

        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat
                        .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        );

        setContentView(R.layout.activity_camera);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

        bodyStatus =
                findViewById(R.id.CHECK);

        repCounter =
                findViewById(R.id.repCounter);

        skeletonOverlay =
                findViewById(R.id.skeletonOverlay);

        // REST VIEWS

        restPanel =
                findViewById(R.id.restPanel);

        restCountdown =
                findViewById(R.id.restCountdown);

        restHint =
                findViewById(R.id.restHint);

        restProgress =
                findViewById(R.id.restProgress);

        skipRestButton =
                findViewById(R.id.skipRestButton);

        restPanel.setVisibility(View.GONE);

        skipRestButton.setEnabled(false);

        restProgress.setMax((int) restTotalMs);

        restProgress.setProgress(0);

        skipRestButton.setOnClickListener(
                view -> skipRest()
        );

        // COMPLETION VIEWS

        completionPanel =
                findViewById(R.id.completionPanel);

        completionXp =
                findViewById(R.id.completionXp);

        completionXpCaption =
                findViewById(R.id.completionXpCaption);

        returnHomeButton =
                findViewById(R.id.returnHomeButton);

        completionPanel.setVisibility(View.GONE);

        returnHomeButton.setOnClickListener(
                view -> returnToHome()
        );

        // VOICE ASSISTANT

        voiceAssistant =
                new VoiceAssistant(this);

        voiceAssistant.initialize();

        cameraExecutor =
                Executors.newSingleThreadExecutor();

        // INITIAL SQUAT STATE

        skeletonOverlay.setLeftSideOnly(false);

        skeletonOverlay.setPlankMode(false);

        skeletonOverlay.setCorrectForm(false);

        updateSquatCounter(0);

        bodyStatus.setText(
                "Get into position"
        );

        updateOverlayRotation();

        // CAMERA PERMISSION

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED) {

            initializeCamera();

        } else {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{
                            Manifest.permission.CAMERA
                    },
                    CAMERA_PERMISSION
            );
        }
    }

    // =====================================
    // MEDIAPIPE INITIALIZATION
    // =====================================

    private void initializeCamera() {

        setupPoseLandmarker();

        startCamera();
    }

    private void setupPoseLandmarker() {

        BaseOptions baseOptions =
                BaseOptions.builder()
                        .setModelAssetPath(
                                "pose_landmarker_lite.task"
                        )
                        .build();

        PoseLandmarker.PoseLandmarkerOptions options =
                PoseLandmarker.PoseLandmarkerOptions.builder()

                        .setBaseOptions(baseOptions)

                        .setRunningMode(
                                RunningMode.LIVE_STREAM
                        )

                        .setResultListener((result, image) -> {

                            if (result.landmarks().isEmpty()) {

                                runOnUiThread(
                                        this::onPoseLost
                                );

                                return;
                            }

                            List<NormalizedLandmark> landmarks =
                                    result.landmarks().get(0);

                            runOnUiThread(() ->
                                    processPose(landmarks)
                            );
                        })

                        .setErrorListener(error -> {

                            Log.e(
                                    TAG,
                                    "MediaPipe error",
                                    error
                            );

                            runOnUiThread(() -> {

                                if (workoutStage !=
                                        ExerciseStage.COMPLETE) {

                                    bodyStatus.setText(
                                            R.string.MediaPiperror
                                    );
                                }
                            });
                        })

                        .build();

        posemarker =
                PoseLandmarker.createFromOptions(
                        this,
                        options
                );
    }

    // =====================================
    // ORIENTATION HANDLING
    // =====================================

    private boolean isLandscape() {

        return getResources()
                .getConfiguration()
                .orientation ==
                Configuration.ORIENTATION_LANDSCAPE;
    }

    @Override
    public void onConfigurationChanged(
            Configuration newConfig
    ) {

        super.onConfigurationChanged(newConfig);

        // Return to portrait after completion.

        if (workoutStage == ExerciseStage.COMPLETE) {

            if (newConfig.orientation ==
                    Configuration.ORIENTATION_PORTRAIT) {

                completionPanel.post(
                        this::showCompletionWhenPortrait
                );
            }

            return;
        }

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.post(() -> {

            updateCameraTargetRotation();

            updateOverlayRotation();

            // Begin push-up positioning once
            // automatic landscape rotation finishes.

            if (waitingForLandscape &&
                    landscapeLockRequested &&
                    isLandscape()) {

                beginPushUpPositioning();

            } else if (!isLandscape() &&
                    (workoutStage == ExerciseStage.PUSH_UP ||
                            workoutStage ==
                                    ExerciseStage.PUSH_UP_POSITIONING ||
                            workoutStage == ExerciseStage.PLANK)) {

                if (workoutStage == ExerciseStage.PLANK) {

                    plankDetector.update(
                            null,
                            SystemClock.elapsedRealtime()
                    );

                } else {

                    pushUpDetector.pauseForOrientation();

                    workoutMetrics.stopExercise(
                            FreestyleRecords.PUSHUPS
                    );
                }

                skeletonOverlay.setCorrectForm(false);

                bodyStatus.setText(
                        "Rotate phone back to landscape"
                );
            }
        });
    }

    private void updateOverlayRotation() {

        int rotation =
                getWindowManager()
                        .getDefaultDisplay()
                        .getRotation();

        skeletonOverlay.setDisplayRotation(
                rotation
        );
    }

    private void updateCameraTargetRotation() {

        int rotation =
                getWindowManager()
                        .getDefaultDisplay()
                        .getRotation();

        if (cameraPreview != null) {

            cameraPreview.setTargetRotation(
                    rotation
            );
        }

        if (cameraAnalysis != null) {

            cameraAnalysis.setTargetRotation(
                    rotation
            );
        }

        Log.d(
                TAG,
                "DISPLAY_ROTATION=" + rotation
        );
    }

    // =====================================
    // MAIN POSE PROCESSING
    // =====================================

    private void processPose(
            List<NormalizedLandmark> landmarks
    ) {

        if (workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {

            skeletonOverlay.setLandmarks(null);

            return;
        }

        // Pause detection during orientation changes.

        if (waitingForLandscape ||
                (!isLandscape() &&
                        (workoutStage == ExerciseStage.PUSH_UP ||
                                workoutStage ==
                                        ExerciseStage.PUSH_UP_POSITIONING ||
                                workoutStage == ExerciseStage.PLANK))) {

            skeletonOverlay.setLandmarks(null);

            if (workoutStage == ExerciseStage.PUSH_UP) {

                workoutMetrics.stopExercise(
                        FreestyleRecords.PUSHUPS
                );
            }

            if (workoutStage == ExerciseStage.PLANK) {

                plankDetector.update(
                        null,
                        SystemClock.elapsedRealtime()
                );

                skeletonOverlay.setCorrectForm(false);

                bodyStatus.setText(
                        "Rotate phone back to landscape"
                );
            }

            return;
        }

        switch (workoutStage) {

            case SQUAT:

                if (!areSquatLandmarksVisible(landmarks)) {

                    onSquatTrackingMissing();

                    return;
                }

                handleSquat(landmarks);

                break;

            case PUSH_UP_POSITIONING:
            case PUSH_UP:

                skeletonOverlay.setLandmarks(landmarks);

                processPushUp(landmarks);

                break;

            case PLANK:

                skeletonOverlay.setLandmarks(landmarks);

                processPlank(landmarks);

                break;

            case REST:
            case COMPLETE:

                break;
        }
    }

    // =====================================
    // SQUAT LANDMARK VALIDATION
    // =====================================

    private boolean areSquatLandmarksVisible(
            List<NormalizedLandmark> landmarks
    ) {

        if (landmarks == null ||
                landmarks.size() <= 28) {

            return false;
        }

        for (int index : SQUAT_LANDMARKS) {

            NormalizedLandmark p =
                    landmarks.get(index);

            if (!Float.isFinite(p.x()) ||
                    !Float.isFinite(p.y())) {

                return false;
            }

            if (p.x() < -0.05f ||
                    p.x() > 1.05f ||
                    p.y() < -0.05f ||
                    p.y() > 1.05f) {

                return false;
            }
        }

        return true;
    }

    // =====================================
    // SQUAT DETECTION
    // =====================================

    private void handleSquat(
            List<NormalizedLandmark> landmarks
    ) {

        long now =
                SystemClock.elapsedRealtime();

        squatMissingSince = 0;

        squatLossConfirmed = false;

        skeletonOverlay.setLandmarks(landmarks);

        ExerciseResult result =
                squatDetector.detect(landmarks);

        skeletonOverlay.setCorrectForm(
                result.correctForm
        );

        updateSquatCounter(
                result.count
        );

        // WAIT UNTIL READY

        if (!squatSessionReady) {

            if (squatDetector.isReady()) {

                if (squatReadySince == 0) {

                    squatReadySince = now;
                }

                bodyStatus.setText(
                        "Body detected"
                );

                if (now - squatReadySince >=
                        SQUAT_READY_DELAY) {

                    squatSessionReady = true;

                    squatReadySince = 0;

                    bodyStatus.setText(
                            "Begin"
                    );

                    voiceAssistant.speak(
                            "Begin."
                    );
                }

            } else {

                squatReadySince = 0;

                bodyStatus.setText(
                        "Stand upright"
                );
            }

            return;
        }

        // RECORD ACTIVE SQUAT TIME

        workoutMetrics.recordFrame(
                FreestyleRecords.SQUATS,
                now,
                result.correctForm || result.newRep
        );

        // SIMPLIFIED BAD-FORM WARNING

        warnForSustainedBadForm(
                !result.correctForm,
                "Adjust your posture."
        );

        // REP COMPLETION

        if (result.newRep) {

            if (result.complete) {

                workoutMetrics.stopExercise(
                        FreestyleRecords.SQUATS
                );

                startRest(
                        ExerciseStage.PUSH_UP_POSITIONING
                );

            } else {

                voiceAssistant.speak(
                        numberToSpeech(result.count)
                );
            }

        } else {

            bodyStatus.setText(
                    "Begin"
            );
        }
    }

    // =====================================
    // TRACKING LOSS
    // =====================================

    private void onPoseLost() {

        if (workoutStage == ExerciseStage.COMPLETE) {

            return;
        }

        if (workoutStage == ExerciseStage.REST) {

            skeletonOverlay.setLandmarks(null);

            return;
        }

        if (waitingForLandscape) {

            skeletonOverlay.setLandmarks(null);

            return;
        }

        if (workoutStage == ExerciseStage.SQUAT) {

            onSquatTrackingMissing();

        } else if (
                workoutStage == ExerciseStage.PUSH_UP_POSITIONING ||
                        workoutStage == ExerciseStage.PUSH_UP) {

            skeletonOverlay.setLandmarks(null);

            skeletonOverlay.setCorrectForm(false);

            bodyStatus.setText(
                    R.string.no_body_detected
            );

            processPushUp(null);

        } else if (workoutStage == ExerciseStage.PLANK) {

            skeletonOverlay.setLandmarks(null);

            skeletonOverlay.setCorrectForm(false);

            plankDetector.update(
                    null,
                    SystemClock.elapsedRealtime()
            );

            bodyStatus.setText(
                    isLandscape()
                            ? "No body detected"
                            : "Rotate phone back to landscape"
            );
        }
    }

    private void onSquatTrackingMissing() {

        workoutMetrics.stopExercise(
                FreestyleRecords.SQUATS
        );

        long now =
                SystemClock.elapsedRealtime();

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "No body detected"
        );

        clearBadFormHold();

        if (squatMissingSince == 0) {

            squatMissingSince = now;
        }

        if (!squatLossConfirmed &&
                now - squatMissingSince >= TRACKING_GRACE_MS) {

            squatLossConfirmed = true;

            squatSessionReady = false;

            squatReadySince = 0;

            squatDetector.onTrackingLost();

            Log.d(
                    TAG,
                    "SQUAT_TRACKING_LOST"
            );
        }
    }

    private void updateSquatCounter(int count) {

        repCounter.setText(
                "Squats: "
                        + count
                        + " / "
                        + SquatDetector.SQUAT_LIMIT
        );
    }

    private String numberToSpeech(int count) {

        switch (count) {

            case 1:
                return "One";

            case 2:
                return "Two";

            case 3:
                return "Three";

            case 4:
                return "Four";

            case 5:
                return "Five";

            default:
                return String.valueOf(count);
        }
    }

    // =====================================
    // AUTOMATIC LANDSCAPE TRANSITION
    // =====================================

    private void transitionToPushUpPositioning() {

        waitingForLandscape = true;

        landscapeTransitionDone = false;

        landscapeLockRequested = true;

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        updateSquatCounter(
                SquatDetector.SQUAT_LIMIT
        );

        bodyStatus.setText(
                "Get ready for push-ups"
        );

        // Automatically switch to landscape.
        // No physical orientation sensor required.
        // No rotation voice instruction.

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        );

        // Handle devices already in landscape.

        if (isLandscape()) {

            skeletonOverlay.post(() -> {

                updateCameraTargetRotation();

                updateOverlayRotation();

                beginPushUpPositioning();
            });
        }
    }

    // =====================================
    // PUSH-UP POSITIONING
    // =====================================

    private void beginPushUpPositioning() {

        if (!waitingForLandscape ||
                landscapeTransitionDone ||
                !isLandscape()) {

            return;
        }

        landscapeTransitionDone = true;

        waitingForLandscape = false;

        workoutStage =
                ExerciseStage.PUSH_UP_POSITIONING;

        pushUpDetector.reset();

        skeletonOverlay.setLeftSideOnly(true);

        skeletonOverlay.setPlankMode(false);

        updateOverlayRotation();

        skeletonOverlay.setCorrectForm(false);

        skeletonOverlay.setLandmarks(null);

        repCounter.setText(
                "Push-ups: 0 / " + PUSH_UP_LIMIT
        );

        bodyStatus.setText(
                "Get into push-up position"
        );

        voiceAssistant.speak(
                "Push-up position. Left side to camera."
        );
    }

    // =====================================
    // PUSH-UP DETECTION
    // =====================================

    private void processPushUp(
            List<NormalizedLandmark> landmarks
    ) {

        long now =
                SystemClock.elapsedRealtime();

        PushUpDetector.Result result =
                pushUpDetector.update(
                        landmarks,
                        now
                );

        skeletonOverlay.setCorrectForm(
                result.green
        );

        // RECORD ACTIVE PUSH-UP TIME

        workoutMetrics.recordFrame(
                FreestyleRecords.PUSHUPS,
                now,
                workoutStage == ExerciseStage.PUSH_UP
                        && landmarks != null
                        && result.green
                        && !result.paused
        );

        if (result.becameReady) {

            workoutStage =
                    ExerciseStage.PUSH_UP;

            clearBadFormHold();

            bodyStatus.setText(
                    "Ready - Begin push-ups"
            );

            voiceAssistant.speak(
                    "Begin."
            );
        }

        if (result.newRep) {

            repCounter.setText(
                    "Push-ups: "
                            + result.reps
                            + " / "
                            + PUSH_UP_LIMIT
            );

            if (!result.completed) {

                voiceAssistant.speak(
                        numberToSpeech(result.reps)
                );
            }
        }

        if (result.paused) {

            bodyStatus.setText(
                    "Adjust push-up position"
            );
        }

        // SIMPLIFIED BAD-FORM WARNING

        warnForSustainedBadForm(
                workoutStage == ExerciseStage.PUSH_UP
                        && landmarks != null
                        && !result.green,
                "Adjust your posture."
        );

        if (result.completed) {

            workoutMetrics.stopExercise(
                    FreestyleRecords.PUSHUPS
            );

            repCounter.setText(
                    "Push-ups: "
                            + PUSH_UP_LIMIT
                            + " / "
                            + PUSH_UP_LIMIT
            );

            bodyStatus.setText(
                    "Push-ups completed"
            );

            startRest(
                    ExerciseStage.PLANK
            );
        }
    }

    // =====================================
    // REST TIMER
    // =====================================

    private void startRest(
            ExerciseStage nextStage
    ) {

        if (workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {

            return;
        }

        restHandler.removeCallbacks(restTicker);

        int restSeconds =
                FitXPreferences.getRestDurationSeconds(
                        this
                );

        restTotalMs =
                restSeconds * 1000L;

        restProgress.setMax(
                (int) restTotalMs
        );

        nextStageAfterRest = nextStage;

        restStartedAt =
                SystemClock.elapsedRealtime();

        workoutStage =
                ExerciseStage.REST;

        clearBadFormHold();

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "Rest time"
        );

        restPanel.setVisibility(
                View.VISIBLE
        );

        skipRestButton.setEnabled(false);

        restProgress.setProgress(0);

        updateRestUi(0);

        // Short and necessary voice guidance.

        voiceAssistant.speak(
                "Rest for "
                        + restSeconds
                        + " seconds."
        );

        restHandler.post(restTicker);

        Log.i(
                TAG,
                "REST_STARTED next=" + nextStage
                        + " duration=" + restSeconds
        );
    }

    // =====================================
    // REST COUNTDOWN
    // =====================================

    private void updateRestUi(long elapsedMs) {

        long elapsed = Math.max(
                0L,
                Math.min(
                        elapsedMs,
                        restTotalMs
                )
        );

        long remaining =
                restTotalMs - elapsed;

        int secondsLeft = (int) (
                (remaining + 999L) / 1000L
        );

        restCountdown.setText(
                String.format(
                        Locale.US,
                        "%02d:%02d",
                        secondsLeft / 60,
                        secondsLeft % 60
                )
        );

        restProgress.setProgress(
                (int) elapsed
        );

        boolean canSkip =
                elapsed >= REST_MANDATORY_MS;

        skipRestButton.setEnabled(
                canSkip
        );

        if (canSkip) {

            skipRestButton.setText(
                    "Skip Rest"
            );

        } else {

            long untilSkip =
                    REST_MANDATORY_MS - elapsed;

            int unlockIn = (int) (
                    (untilSkip + 999L) / 1000L
            );

            skipRestButton.setText(
                    "Skip unlocks in "
                            + unlockIn
                            + "s"
            );
        }

        String nextName =
                nextStageAfterRest == ExerciseStage.PLANK
                        ? "Plank"
                        : "Push-ups";

        restHint.setText(
                "Next exercise: " + nextName
        );
    }

    // =====================================
    // SKIP REST
    // =====================================

    private void skipRest() {

        if (workoutStage != ExerciseStage.REST) {

            return;
        }

        long elapsed =
                SystemClock.elapsedRealtime()
                        - restStartedAt;

        if (elapsed < REST_MANDATORY_MS) {

            return;
        }

        finishRest(true);
    }

    // =====================================
    // FINISH REST
    // =====================================

    private void finishRest(boolean skipped) {

        if (workoutStage != ExerciseStage.REST) {

            return;
        }

        restHandler.removeCallbacks(restTicker);

        restPanel.setVisibility(View.GONE);

        skipRestButton.setEnabled(false);

        ExerciseStage destination =
                nextStageAfterRest;

        nextStageAfterRest = null;

        restStartedAt = 0;

        Log.i(
                TAG,
                "REST_FINISHED skipped="
                        + skipped
                        + " next="
                        + destination
        );

        if (destination ==
                ExerciseStage.PUSH_UP_POSITIONING) {

            workoutStage =
                    ExerciseStage.PUSH_UP_POSITIONING;

            // Automatic landscape rotation.

            transitionToPushUpPositioning();

        } else if (destination ==
                ExerciseStage.PLANK) {

            beginPlankStage();

            voiceAssistant.speak(
                    "Plank position."
            );
        }
    }

    // =====================================
    // PLANK INITIALIZATION
    // =====================================

    private void beginPlankStage() {

        workoutStage =
                ExerciseStage.PLANK;

        clearBadFormHold();

        plankHasStarted = false;

        plankDetector.reset();

        skeletonOverlay.setLeftSideOnly(true);

        skeletonOverlay.setPlankMode(true);

        skeletonOverlay.setCorrectForm(false);

        skeletonOverlay.setLandmarks(null);

        updateOverlayRotation();

        repCounter.setText(
                "Plank: 0 / "
                        + PlankDetector.TARGET_SECONDS
                        + " s"
        );

        bodyStatus.setText(
                "Get into plank position"
        );

        Log.i(
                TAG,
                "PLANK_STAGE_STARTED"
        );
    }

    // =====================================
    // PLANK DETECTION
    // =====================================

    private void processPlank(
            List<NormalizedLandmark> landmarks
    ) {

        PlankDetector.Result result =
                plankDetector.update(
                        landmarks,
                        SystemClock.elapsedRealtime()
                );

        skeletonOverlay.setCorrectForm(
                result.goodForm
        );

        // Record verified plank hold duration.

        workoutMetrics.recordPlankSeconds(
                result.elapsedSeconds
        );

        repCounter.setText(
                "Plank: "
                        + result.elapsedSeconds
                        + " / "
                        + PlankDetector.TARGET_SECONDS
                        + " s"
        );

        if (result.completed) {

            completeWorkout();

            return;
        }

        if (result.startedNow || result.running) {

            plankHasStarted = true;
        }

        warnForSustainedBadForm(
                plankHasStarted
                        && result.bodyVisible
                        && !result.goodForm,
                "Adjust your posture."
        );

        if (!result.bodyVisible) {

            skeletonOverlay.setLandmarks(null);

            skeletonOverlay.setCorrectForm(false);

            clearBadFormHold();

            bodyStatus.setText(
                    "No body detected"
            );

            return;
        }

        if (result.startedNow) {

            bodyStatus.setText(
                    "Hold"
            );

            voiceAssistant.speak(
                    "Begin."
            );

            return;
        }

        if (result.running) {

            bodyStatus.setText(
                    "Hold"
            );

            return;
        }

        if (!result.goodForm) {

            bodyStatus.setText(
                    "Adjust plank posture"
            );

            return;
        }

        bodyStatus.setText(
                "Hold position"
        );
    }

    // =====================================
    // BAD-FORM VOICE FEEDBACK
    // =====================================

    private void clearBadFormHold() {

        badFormSince = 0L;

        warningStage = null;
    }

    private void warnForSustainedBadForm(
            boolean badForm,
            String guidance
    ) {

        if (workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {

            clearBadFormHold();

            return;
        }

        if (warningStage != workoutStage) {

            badFormSince = 0L;

            warningStage = workoutStage;
        }

        if (!badForm) {

            badFormSince = 0L;

            return;
        }

        long now =
                SystemClock.elapsedRealtime();

        if (badFormSince == 0L) {

            badFormSince = now;

            return;
        }

        if (now - badFormSince >= BAD_FORM_HOLD_MS &&
                (lastBadFormSpokenAt == 0L ||
                        now - lastBadFormSpokenAt >=
                                BAD_FORM_COOLDOWN_MS)) {

            lastBadFormSpokenAt = now;

            voiceAssistant.speak(
                    guidance
            );
        }
    }

    // =====================================
    // WORKOUT COMPLETION
    // =====================================

    private void completeWorkout() {

        if (workoutStage == ExerciseStage.COMPLETE) {

            return;
        }

        workoutStage =
                ExerciseStage.COMPLETE;

        // Stop exercise timers.

        workoutMetrics.stopExercise(
                FreestyleRecords.SQUATS
        );

        workoutMetrics.stopExercise(
                FreestyleRecords.PUSHUPS
        );

        // Save workout duration and MET calories.

        workoutMetrics.saveSession(
                this,
                WorkoutMetrics.MODE_DAILY_QUEST
        );

        clearBadFormHold();

        waitingForLandscape = false;

        restHandler.removeCallbacks(restTicker);

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        skeletonOverlay.setVisibility(View.GONE);

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        restPanel.setVisibility(View.GONE);

        bodyStatus.setVisibility(View.GONE);

        repCounter.setVisibility(View.GONE);

        // =====================================
        // DYNAMIC XP REWARD
        // =====================================

        // Awards 25 XP within scheduled window.
        // Awards 20 XP outside scheduled window.
        // Returns 0 if today's XP was already claimed.

        int earnedXp =
                DailyQuestProgress.completeQuest(this);

        // Update existing reminder system.

        DailyReminderScheduler.onDailyQuestCompleted(
                this
        );

        // =====================================
        // COMPLETION CARD METRICS
        // =====================================

        updateCompletionWorkoutMetrics();

        if (earnedXp > 0) {

            completionXp.setText(
                    "+" + earnedXp + " XP"
            );

            completionXpCaption.setText(
                    "EARNED"
            );

        } else {

            completionXp.setText(
                    "QUEST COMPLETE"
            );

            completionXpCaption.setText(
                    "TODAY'S XP ALREADY CLAIMED"
            );
        }

        // Simplified completion voice.

        voiceAssistant.speak(
                "Quest complete."
        );

        Log.i(
                TAG,
                "WORKOUT_COMPLETED XP=" + earnedXp
        );

        // Automatically return to portrait.

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        completionPanel.post(
                this::showCompletionWhenPortrait
        );
    }

    // =====================================
    // WORKOUT DURATION AND CALORIE SUMMARY
    // =====================================


    private void updateCompletionWorkoutMetrics() {

        // Squat duration.

        setOptionalCompletionText(
                "completionSquatsTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getDurationMillis(
                                FreestyleRecords.SQUATS
                        )
                )
        );

        // Push-up duration.

        setOptionalCompletionText(
                "completionPushupsTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getDurationMillis(
                                FreestyleRecords.PUSHUPS
                        )
                )
        );

        // Plank duration.

        setOptionalCompletionText(
                "completionPlankTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getDurationMillis(
                                FreestyleRecords.PLANK
                        )
                )
        );

        // Total active workout duration.

        setOptionalCompletionText(
                "completionExerciseTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getTotalDurationMillis()
                )
        );

        // MET-based calorie estimate.

        setOptionalCompletionText(
                "completionCaloriesBurned",
                workoutMetrics.getFormattedCalories()
        );

        Log.i(
                TAG,
                "QUEST_METRICS durationMs="
                        + workoutMetrics.getTotalDurationMillis()
                        + " estKcal="
                        + workoutMetrics.getFormattedCalories()
        );
    }


    // =====================================
    // OPTIONAL COMPLETION TEXT HELPER
    // =====================================

    private void setOptionalCompletionText(
            String idName,
            String value
    ) {

        int viewId =
                getResources().getIdentifier(
                        idName,
                        "id",
                        getPackageName()
                );

        // Prevent crashes if the existing XML
        // does not yet contain the new TextViews.

        if (viewId == 0) {

            return;
        }

        TextView valueText =
                findViewById(viewId);

        if (valueText != null) {

            valueText.setText(value);
        }
    }

    // =====================================
    // PORTRAIT COMPLETION CARD
    // =====================================

    private void showCompletionWhenPortrait() {

        if (workoutStage != ExerciseStage.COMPLETE ||
                completionCardShown) {

            return;
        }

        if (getResources()
                .getConfiguration()
                .orientation !=
                Configuration.ORIENTATION_PORTRAIT) {

            return;
        }

        completionCardShown = true;

        completionPanel.setAlpha(0f);

        completionPanel.setScaleX(0.92f);

        completionPanel.setScaleY(0.92f);

        completionPanel.setVisibility(
                View.VISIBLE
        );

        completionPanel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(350)
                .start();

        Log.i(
                TAG,
                "COMPLETION_CARD_SHOWN"
        );
    }

    // =====================================
    // RETURN HOME
    // =====================================

    private void returnToHome() {

        if (workoutStage != ExerciseStage.COMPLETE) {

            return;
        }

        finish();
    }

    // =====================================
    // CAMERA SETUP
    // =====================================

    private void startCamera() {

        PreviewView previewView =
                findViewById(R.id.cameraView);

        Preview preview =
                new Preview.Builder().build();

        cameraPreview = preview;

        preview.setSurfaceProvider(
                previewView.getSurfaceProvider()
        );

        ImageAnalysis analysis =
                new ImageAnalysis.Builder()
                        .setBackpressureStrategy(
                                ImageAnalysis
                                        .STRATEGY_KEEP_ONLY_LATEST
                        )
                        .build();

        cameraAnalysis = analysis;

        previewView.post(() -> {

            updateCameraTargetRotation();

            updateOverlayRotation();
        });

        analysis.setAnalyzer(
                cameraExecutor,
                image -> {

                    try {

                        Bitmap bitmap =
                                image.toBitmap();

                        MPImage mpImage =
                                new BitmapImageBuilder(
                                        bitmap
                                ).build();

                        ImageProcessingOptions processing =
                                ImageProcessingOptions.builder()
                                        .setRotationDegrees(
                                                image.getImageInfo()
                                                        .getRotationDegrees()
                                        )
                                        .build();

                        long timestamp =
                                SystemClock.elapsedRealtimeNanos()
                                        / 1_000_000L;

                        posemarker.detectAsync(
                                mpImage,
                                processing,
                                timestamp
                        );

                    } catch (Exception e) {

                        Log.e(
                                TAG,
                                "Camera frame processing failed",
                                e
                        );

                    } finally {

                        image.close();
                    }
                }
        );

        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);

        future.addListener(() -> {

            try {

                ProcessCameraProvider provider =
                        future.get();

                provider.unbindAll();

                provider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis
                );

            } catch (Exception e) {

                Log.e(
                        TAG,
                        "Camera initialization failed",
                        e
                );
            }

        }, ContextCompat.getMainExecutor(this));
    }

    // =====================================
    // CAMERA PERMISSION
    // =====================================

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults
    ) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == CAMERA_PERMISSION &&
                grantResults.length > 0 &&
                grantResults[0] ==
                        PackageManager.PERMISSION_GRANTED) {

            initializeCamera();

        } else {

            finish();
        }
    }

    // =====================================
    // ACTIVITY LIFECYCLE
    // =====================================

    @Override
    protected void onPause() {

        // Stop exercise timing when leaving
        // the active workout screen.

        workoutMetrics.stopExercise(
                FreestyleRecords.SQUATS
        );

        workoutMetrics.stopExercise(
                FreestyleRecords.PUSHUPS
        );

        super.onPause();
    }

    // =====================================
    // CLEANUP
    // =====================================

    @Override
    protected void onDestroy() {

        restHandler.removeCallbacks(
                restTicker
        );

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        if (posemarker != null) {

            posemarker.close();

            posemarker = null;
        }

        if (cameraExecutor != null) {

            cameraExecutor.shutdown();
        }

        super.onDestroy();
    }
}
