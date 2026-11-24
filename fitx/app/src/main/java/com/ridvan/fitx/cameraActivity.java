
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

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class cameraActivity extends AppCompatActivity {

    private static final String TAG = "FitXCamera";
    private static final int CAMERA_PERMISSION = 101;

    private static final long SQUAT_READY_DELAY = 1500L;
    private static final long TRACKING_GRACE_MS = 700L;

    private static final long BAD_FORM_HOLD_MS = 1500L;
    private static final long BAD_FORM_COOLDOWN_MS = 5000L;

    private static final int PUSH_UP_LIMIT = 5;

    private static final int[] SQUAT_LANDMARKS = {
            11, 12, 23, 24, 25, 26, 27, 28
    };

    // Workout metrics and calorie coordination.

    private final WorkoutMetrics workoutMetrics =
            new WorkoutMetrics();

    private final ActiveMotionTimer motionTimer =
            new ActiveMotionTimer(workoutMetrics);

    private long calorieSessionId = 0L;

    private volatile boolean activityResumed = false;
    private volatile boolean cameraProcessingEnded = false;

    // Rest configuration.

    private long restTotalMs =
            FitXPreferences.DEFAULT_REST_SECONDS * 1000L;

    private static final long REST_MANDATORY_MS =
            FitXPreferences.MINIMUM_REST_SECONDS * 1000L;

    private static final long REST_TICK_MS = 100L;

    // Camera.

    private PoseLandmarker posemarker;
    private ExecutorService cameraExecutor;

    private Preview cameraPreview;
    private ImageAnalysis cameraAnalysis;
    private ProcessCameraProvider cameraProvider;

    private TextView bodyStatus;
    private TextView repCounter;

    private SkeletonOverlayView skeletonOverlay;
    private VoiceAssistant voiceAssistant;

    // Bad-form feedback.

    private ExerciseStage warningStage = null;
    private long badFormSince = 0L;
    private long lastBadFormSpokenAt = 0L;

    private boolean plankHasStarted = false;

    // Rest UI.

    private View restPanel;
    private TextView restCountdown;
    private TextView restHint;
    private ProgressBar restProgress;
    private Button skipRestButton;

    // Completion UI.

    private View completionPanel;
    private TextView completionXp;
    private TextView completionXpCaption;
    private Button returnHomeButton;

    private boolean completionCardShown = false;

    // Exercise detectors.

    private final SquatDetector squatDetector =
            new SquatDetector();

    private final PushUpDetector pushUpDetector =
            new PushUpDetector();

    private final PlankDetector plankDetector =
            new PlankDetector();

    private ExerciseStage workoutStage =
            ExerciseStage.SQUAT;

    // Squat readiness.

    private long squatReadySince = 0L;
    private long squatMissingSince = 0L;

    private boolean squatSessionReady = false;
    private boolean squatLossConfirmed = false;

    // Orientation.

    private boolean waitingForLandscape = false;
    private boolean landscapeTransitionDone = false;
    private boolean landscapeLockRequested = false;

    // Rest state.

    private final Handler restHandler =
            new Handler(Looper.getMainLooper());

    private long restStartedAt = 0L;

    private ExerciseStage nextStageAfterRest = null;

    private final Runnable restTicker = new Runnable() {

        @Override
        public void run() {

            if (!activityResumed ||
                    workoutStage != ExerciseStage.REST) {
                return;
            }

            long elapsed =
                    SystemClock.elapsedRealtime() - restStartedAt;

            updateRestUi(elapsed);

            if (elapsed >= restTotalMs) {

                finishRest(false);

            } else {

                restHandler.postDelayed(this, REST_TICK_MS);
            }
        }
    };

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false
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

        bodyStatus = findViewById(R.id.CHECK);
        repCounter = findViewById(R.id.repCounter);
        skeletonOverlay = findViewById(R.id.skeletonOverlay);

        restPanel = findViewById(R.id.restPanel);
        restCountdown = findViewById(R.id.restCountdown);
        restHint = findViewById(R.id.restHint);
        restProgress = findViewById(R.id.restProgress);
        skipRestButton = findViewById(R.id.skipRestButton);

        restPanel.setVisibility(View.GONE);
        skipRestButton.setEnabled(false);

        restProgress.setMax((int) restTotalMs);
        restProgress.setProgress(0);

        skipRestButton.setOnClickListener(
                view -> skipRest()
        );

        completionPanel = findViewById(R.id.completionPanel);
        completionXp = findViewById(R.id.completionXp);

        completionXpCaption =
                findViewById(R.id.completionXpCaption);

        returnHomeButton =
                findViewById(R.id.returnHomeButton);

        completionPanel.setVisibility(View.GONE);

        returnHomeButton.setOnClickListener(
                view -> returnToHome()
        );

        voiceAssistant = new VoiceAssistant(this);
        voiceAssistant.initialize();

        cameraExecutor =
                Executors.newSingleThreadExecutor();

        skeletonOverlay.setLeftSideOnly(false);
        skeletonOverlay.setPlankMode(false);
        skeletonOverlay.setCorrectForm(false);

        updateSquatCounter(0);

        bodyStatus.setText("Get into position");

        updateOverlayRotation();

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED) {

            initializeCamera();

        } else {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION
            );
        }
    }

    // =====================================
    // CALORIE SESSION COORDINATION
    // =====================================

    private void beginCalorieSession() {

        if (calorieSessionId == 0L &&
                workoutStage != ExerciseStage.COMPLETE) {

            calorieSessionId =
                    ActivityCaloriesManager.beginCameraSession();
        }
    }

    private void endCalorieSession() {

        if (calorieSessionId != 0L) {

            ActivityCaloriesManager.endCameraSession(
                    calorieSessionId
            );

            calorieSessionId = 0L;
        }
    }

    // =====================================
    // MEDIAPIPE
    // =====================================

    private void initializeCamera() {

        try {

            setupPoseLandmarker();
            startCamera();

        } catch (Exception e) {

            Log.e(TAG, "Camera initialization failed", e);
            finish();
        }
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

                        .setRunningMode(RunningMode.LIVE_STREAM)

                        .setResultListener((result, image) -> {

                            if (!activityResumed ||
                                    cameraProcessingEnded) {
                                return;
                            }

                            if (result.landmarks().isEmpty()) {

                                runOnUiThread(this::onPoseLost);
                                return;
                            }

                            List<NormalizedLandmark> landmarks =
                                    result.landmarks().get(0);

                            runOnUiThread(() ->
                                    processPose(landmarks)
                            );
                        })

                        .setErrorListener(error -> {

                            Log.e(TAG, "MediaPipe error", error);

                            runOnUiThread(() -> {

                                if (activityResumed &&
                                        !cameraProcessingEnded) {

                                    bodyStatus.setText(
                                            R.string.MediaPiperror
                                    );
                                }
                            });
                        })

                        .build();

        posemarker =
                PoseLandmarker.createFromOptions(this, options);
    }

    // =====================================
    // ORIENTATION
    // =====================================

    private boolean isLandscape() {

        return getResources()
                .getConfiguration()
                .orientation ==
                Configuration.ORIENTATION_LANDSCAPE;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {

        super.onConfigurationChanged(newConfig);

        if (workoutStage == ExerciseStage.COMPLETE) {

            if (newConfig.orientation ==
                    Configuration.ORIENTATION_PORTRAIT) {

                completionPanel.post(
                        this::showCompletionWhenPortrait
                );
            }

            return;
        }

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        if (workoutStage == ExerciseStage.PLANK) {

            pausePlankTracking();
        }

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.post(() -> {

            if (cameraProcessingEnded || isDestroyed()) {
                return;
            }

            updateCameraTargetRotation();
            updateOverlayRotation();

            if (waitingForLandscape &&
                    landscapeLockRequested &&
                    isLandscape()) {

                beginPushUpPositioning();

            } else if (!isLandscape() &&
                    (workoutStage == ExerciseStage.PUSH_UP ||
                            workoutStage ==
                                    ExerciseStage.PUSH_UP_POSITIONING ||
                            workoutStage == ExerciseStage.PLANK)) {

                if (workoutStage != ExerciseStage.PLANK) {

                    pushUpDetector.pauseForOrientation();
                }

                skeletonOverlay.setCorrectForm(false);

                bodyStatus.setText(
                        "Rotate phone back to landscape"
                );
            }
        });
    }

    private void updateOverlayRotation() {

        int rotation = getWindowManager()
                .getDefaultDisplay()
                .getRotation();

        skeletonOverlay.setDisplayRotation(rotation);
    }

    private void updateCameraTargetRotation() {

        int rotation = getWindowManager()
                .getDefaultDisplay()
                .getRotation();

        if (cameraPreview != null) {

            cameraPreview.setTargetRotation(rotation);
        }

        if (cameraAnalysis != null) {

            cameraAnalysis.setTargetRotation(rotation);
        }

        Log.d(TAG, "DISPLAY_ROTATION=" + rotation);
    }

    // =====================================
    // POSE PROCESSING
    // =====================================

    private void processPose(
            List<NormalizedLandmark> landmarks) {

        if (!activityResumed || cameraProcessingEnded) {
            return;
        }

        if (workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {

            motionTimer.reset();
            skeletonOverlay.setLandmarks(null);

            return;
        }

        if (waitingForLandscape ||
                (!isLandscape() &&
                        (workoutStage == ExerciseStage.PUSH_UP ||
                                workoutStage ==
                                        ExerciseStage.PUSH_UP_POSITIONING ||
                                workoutStage == ExerciseStage.PLANK))) {

            motionTimer.reset();

            skeletonOverlay.setLandmarks(null);

            if (workoutStage == ExerciseStage.PLANK) {

                pausePlankTracking();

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
            List<NormalizedLandmark> landmarks) {

        if (landmarks == null || landmarks.size() <= 28) {
            return false;
        }

        for (int index : SQUAT_LANDMARKS) {

            NormalizedLandmark p = landmarks.get(index);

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
    // SQUATS
    // =====================================

    private void handleSquat(
            List<NormalizedLandmark> landmarks) {

        long now = SystemClock.elapsedRealtime();

        squatMissingSince = 0L;
        squatLossConfirmed = false;

        skeletonOverlay.setLandmarks(landmarks);

        ExerciseResult result =
                squatDetector.detect(landmarks);

        skeletonOverlay.setCorrectForm(result.correctForm);

        updateSquatCounter(result.count);

        if (!squatSessionReady) {

            motionTimer.reset();

            if (squatDetector.isReady()) {

                if (squatReadySince == 0L) {

                    squatReadySince = now;
                }

                bodyStatus.setText("Body detected");

                if (now - squatReadySince >= SQUAT_READY_DELAY) {

                    squatSessionReady = true;
                    squatReadySince = 0L;

                    bodyStatus.setText("Begin");

                    voiceAssistant.speak("Begin.");
                }

            } else {

                squatReadySince = 0L;

                bodyStatus.setText("Stand upright");
            }

            return;
        }

        // Count movement-supported exercise time only.

        motionTimer.update(
                FreestyleRecords.SQUATS,
                landmarks,
                now,
                result.correctForm || result.newRep,
                result.newRep
        );

        warnForSustainedBadForm(
                !result.correctForm,
                "Adjust your posture."
        );

        if (result.newRep) {

            if (result.complete) {

                motionTimer.reset();

                startRest(
                        ExerciseStage.PUSH_UP_POSITIONING
                );

            } else {

                voiceAssistant.speak(
                        numberToSpeech(result.count)
                );
            }

        } else {

            bodyStatus.setText("Begin");
        }
    }

    // =====================================
    // TRACKING LOSS
    // =====================================

    private void onPoseLost() {

        if (!activityResumed || cameraProcessingEnded) {
            return;
        }

        motionTimer.reset();

        if (workoutStage == ExerciseStage.COMPLETE) {
            return;
        }

        if (workoutStage == ExerciseStage.REST ||
                waitingForLandscape) {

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

            bodyStatus.setText(R.string.no_body_detected);

            processPushUp(null);

        } else if (workoutStage == ExerciseStage.PLANK) {

            skeletonOverlay.setLandmarks(null);
            skeletonOverlay.setCorrectForm(false);

            pausePlankTracking();

            bodyStatus.setText(
                    isLandscape()
                            ? "No body detected"
                            : "Rotate phone back to landscape"
            );
        }
    }

    private void onSquatTrackingMissing() {

        motionTimer.reset();

        long now = SystemClock.elapsedRealtime();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText("No body detected");

        clearBadFormHold();

        if (squatMissingSince == 0L) {

            squatMissingSince = now;
        }

        if (!squatLossConfirmed &&
                now - squatMissingSince >= TRACKING_GRACE_MS) {

            squatLossConfirmed = true;
            squatSessionReady = false;
            squatReadySince = 0L;

            squatDetector.onTrackingLost();

            Log.d(TAG, "SQUAT_TRACKING_LOST");
        }
    }

    private void updateSquatCounter(int count) {

        repCounter.setText(
                "Squats: " + count +
                        " / " + SquatDetector.SQUAT_LIMIT
        );
    }

    private String numberToSpeech(int count) {

        switch (count) {

            case 1: return "One";
            case 2: return "Two";
            case 3: return "Three";
            case 4: return "Four";
            case 5: return "Five";

            default:
                return String.valueOf(count);
        }
    }

    // =====================================
    // AUTOMATIC LANDSCAPE TRANSITION
    // =====================================

    private void transitionToPushUpPositioning() {

        motionTimer.reset();

        waitingForLandscape = true;
        landscapeTransitionDone = false;
        landscapeLockRequested = true;

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        updateSquatCounter(SquatDetector.SQUAT_LIMIT);

        bodyStatus.setText("Get ready for push-ups");

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        );

        if (isLandscape()) {

            skeletonOverlay.post(() -> {

                updateCameraTargetRotation();
                updateOverlayRotation();
                beginPushUpPositioning();
            });
        }
    }

    private void beginPushUpPositioning() {

        if (!waitingForLandscape ||
                landscapeTransitionDone ||
                !isLandscape() ||
                cameraProcessingEnded) {
            return;
        }

        motionTimer.reset();

        landscapeTransitionDone = true;
        waitingForLandscape = false;

        workoutStage = ExerciseStage.PUSH_UP_POSITIONING;

        pushUpDetector.reset();

        skeletonOverlay.setLeftSideOnly(true);
        skeletonOverlay.setPlankMode(false);

        updateOverlayRotation();

        skeletonOverlay.setCorrectForm(false);
        skeletonOverlay.setLandmarks(null);

        repCounter.setText(
                "Push-ups: 0 / " + PUSH_UP_LIMIT
        );

        bodyStatus.setText("Get into push-up position");

        voiceAssistant.speak(
                "Push-up position. Left side to camera."
        );
    }

    // =====================================
    // PUSH-UPS
    // =====================================

    private void processPushUp(
            List<NormalizedLandmark> landmarks) {

        long now = SystemClock.elapsedRealtime();

        PushUpDetector.Result result =
                pushUpDetector.update(landmarks, now);

        skeletonOverlay.setCorrectForm(result.green);

        if (result.becameReady) {

            workoutStage = ExerciseStage.PUSH_UP;

            clearBadFormHold();

            bodyStatus.setText("Ready - Begin push-ups");

            voiceAssistant.speak("Begin.");
        }

        motionTimer.update(
                FreestyleRecords.PUSHUPS,
                landmarks,
                now,
                workoutStage == ExerciseStage.PUSH_UP &&
                        landmarks != null &&
                        (result.green || result.newRep) &&
                        !result.paused,
                result.newRep
        );

        if (result.newRep) {

            repCounter.setText(
                    "Push-ups: " + result.reps +
                            " / " + PUSH_UP_LIMIT
            );

            if (!result.completed) {

                voiceAssistant.speak(
                        numberToSpeech(result.reps)
                );
            }
        }

        if (result.paused) {

            bodyStatus.setText("Adjust push-up position");
        }

        warnForSustainedBadForm(
                workoutStage == ExerciseStage.PUSH_UP &&
                        landmarks != null &&
                        !result.green,
                "Adjust your posture."
        );

        if (result.completed) {

            motionTimer.reset();

            repCounter.setText(
                    "Push-ups: " + PUSH_UP_LIMIT +
                            " / " + PUSH_UP_LIMIT
            );

            bodyStatus.setText("Push-ups completed");

            startRest(ExerciseStage.PLANK);
        }
    }

    // =====================================
    // REST
    // =====================================

    private void startRest(ExerciseStage nextStage) {

        if (workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {
            return;
        }

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        restHandler.removeCallbacks(restTicker);

        int restSeconds =
                FitXPreferences.getRestDurationSeconds(this);

        restTotalMs = restSeconds * 1000L;

        restProgress.setMax((int) restTotalMs);

        nextStageAfterRest = nextStage;
        restStartedAt = SystemClock.elapsedRealtime();

        workoutStage = ExerciseStage.REST;

        clearBadFormHold();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText("Rest time");

        restPanel.setVisibility(View.VISIBLE);

        skipRestButton.setEnabled(false);
        restProgress.setProgress(0);

        updateRestUi(0L);

        voiceAssistant.speak(
                "Rest for " + restSeconds + " seconds."
        );

        restHandler.post(restTicker);

        Log.i(
                TAG,
                "REST_STARTED next=" + nextStage +
                        " duration=" + restSeconds
        );
    }

    private void updateRestUi(long elapsedMs) {

        long elapsed =
                Math.max(0L, Math.min(elapsedMs, restTotalMs));

        long remaining = restTotalMs - elapsed;

        int secondsLeft =
                (int) ((remaining + 999L) / 1000L);

        restCountdown.setText(
                String.format(
                        Locale.US,
                        "%02d:%02d",
                        secondsLeft / 60,
                        secondsLeft % 60
                )
        );

        restProgress.setProgress((int) elapsed);

        boolean canSkip = elapsed >= REST_MANDATORY_MS;

        skipRestButton.setEnabled(canSkip);

        if (canSkip) {

            skipRestButton.setText("Skip Rest");

        } else {

            long untilSkip = REST_MANDATORY_MS - elapsed;

            int unlockIn =
                    (int) ((untilSkip + 999L) / 1000L);

            skipRestButton.setText(
                    "Skip unlocks in " + unlockIn + "s"
            );
        }

        String nextName =
                nextStageAfterRest == ExerciseStage.PLANK
                        ? "Plank"
                        : "Push-ups";

        restHint.setText("Next exercise: " + nextName);
    }

    private void skipRest() {

        if (workoutStage != ExerciseStage.REST) {
            return;
        }

        long elapsed =
                SystemClock.elapsedRealtime() - restStartedAt;

        if (elapsed < REST_MANDATORY_MS) {
            return;
        }

        finishRest(true);
    }

    private void finishRest(boolean skipped) {

        if (workoutStage != ExerciseStage.REST) {
            return;
        }

        restHandler.removeCallbacks(restTicker);

        restPanel.setVisibility(View.GONE);
        skipRestButton.setEnabled(false);

        ExerciseStage destination = nextStageAfterRest;

        nextStageAfterRest = null;
        restStartedAt = 0L;

        Log.i(
                TAG,
                "REST_FINISHED skipped=" + skipped +
                        " next=" + destination
        );

        if (destination ==
                ExerciseStage.PUSH_UP_POSITIONING) {

            workoutStage = ExerciseStage.PUSH_UP_POSITIONING;

            transitionToPushUpPositioning();

        } else if (destination == ExerciseStage.PLANK) {

            beginPlankStage();

            voiceAssistant.speak("Plank position.");
        }
    }

    // =====================================
    // PLANK
    // =====================================

    private void beginPlankStage() {

        motionTimer.reset();

        workoutStage = ExerciseStage.PLANK;

        clearBadFormHold();

        plankHasStarted = false;

        plankDetector.reset();

        skeletonOverlay.setLeftSideOnly(true);
        skeletonOverlay.setPlankMode(true);
        skeletonOverlay.setCorrectForm(false);
        skeletonOverlay.setLandmarks(null);

        updateOverlayRotation();

        repCounter.setText(
                "Plank: 0 / " +
                        PlankDetector.TARGET_SECONDS + " s"
        );

        bodyStatus.setText("Get into plank position");

        Log.i(TAG, "PLANK_STAGE_STARTED");
    }

    private void pausePlankTracking() {

        if (workoutStage != ExerciseStage.PLANK) {
            return;
        }

        PlankDetector.Result result =
                plankDetector.update(
                        null,
                        SystemClock.elapsedRealtime()
                );

        workoutMetrics.recordPlankSeconds(
                result.elapsedSeconds
        );
    }

    private void processPlank(
            List<NormalizedLandmark> landmarks) {

        PlankDetector.Result result =
                plankDetector.update(
                        landmarks,
                        SystemClock.elapsedRealtime()
                );

        skeletonOverlay.setCorrectForm(result.goodForm);

        workoutMetrics.recordPlankSeconds(
                result.elapsedSeconds
        );

        repCounter.setText(
                "Plank: " + result.elapsedSeconds +
                        " / " + PlankDetector.TARGET_SECONDS + " s"
        );

        if (result.completed) {

            completeWorkout();
            return;
        }

        if (result.startedNow || result.running) {

            plankHasStarted = true;
        }

        warnForSustainedBadForm(
                plankHasStarted &&
                        result.bodyVisible &&
                        !result.goodForm,
                "Adjust your posture."
        );

        if (!result.bodyVisible) {

            skeletonOverlay.setLandmarks(null);
            skeletonOverlay.setCorrectForm(false);

            clearBadFormHold();

            bodyStatus.setText("No body detected");

            return;
        }

        if (result.startedNow) {

            bodyStatus.setText("Hold");
            voiceAssistant.speak("Begin.");

            return;
        }

        if (result.running) {

            bodyStatus.setText("Hold");
            return;
        }

        if (!result.goodForm) {

            bodyStatus.setText("Adjust plank posture");
            return;
        }

        bodyStatus.setText("Hold position");
    }

    // =====================================
    // VOICE WARNINGS
    // =====================================

    private void clearBadFormHold() {

        badFormSince = 0L;
        warningStage = null;
    }

    private void warnForSustainedBadForm(
            boolean badForm,
            String guidance) {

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

        long now = SystemClock.elapsedRealtime();

        if (badFormSince == 0L) {

            badFormSince = now;
            return;
        }

        if (now - badFormSince >= BAD_FORM_HOLD_MS &&
                (lastBadFormSpokenAt == 0L ||
                        now - lastBadFormSpokenAt >=
                                BAD_FORM_COOLDOWN_MS)) {

            lastBadFormSpokenAt = now;

            voiceAssistant.speak(guidance);
        }
    }

    // =====================================
    // COMPLETION
    // =====================================

    private void completeWorkout() {

        if (workoutStage == ExerciseStage.COMPLETE) {
            return;
        }

        workoutStage = ExerciseStage.COMPLETE;

        cameraProcessingEnded = true;

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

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

        stopCameraProcessing();

        // End workout-aware walking exclusion.
        // The manager handles the delayed sensor guard.

        endCalorieSession();

        restPanel.setVisibility(View.GONE);
        bodyStatus.setVisibility(View.GONE);
        repCounter.setVisibility(View.GONE);

        int earnedXp =
                DailyQuestProgress.completeQuest(this);

        DailyReminderScheduler.onDailyQuestCompleted(this);

        updateCompletionWorkoutMetrics();

        if (earnedXp > 0) {

            completionXp.setText("+" + earnedXp + " XP");
            completionXpCaption.setText("EARNED");

        } else {

            completionXp.setText("QUEST COMPLETE");

            completionXpCaption.setText(
                    "TODAY'S XP ALREADY CLAIMED"
            );
        }

        voiceAssistant.speak("Quest complete.");

        Log.i(TAG, "WORKOUT_COMPLETED XP=" + earnedXp);

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        completionPanel.post(
                this::showCompletionWhenPortrait
        );
    }

    private void updateCompletionWorkoutMetrics() {

        setOptionalCompletionText(
                "completionSquatsTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getDurationMillis(
                                FreestyleRecords.SQUATS
                        )
                )
        );

        setOptionalCompletionText(
                "completionPushupsTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getDurationMillis(
                                FreestyleRecords.PUSHUPS
                        )
                )
        );

        setOptionalCompletionText(
                "completionPlankTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getDurationMillis(
                                FreestyleRecords.PLANK
                        )
                )
        );

        setOptionalCompletionText(
                "completionExerciseTime",
                WorkoutMetrics.formatDuration(
                        workoutMetrics.getTotalDurationMillis()
                )
        );

        setOptionalCompletionText(
                "completionCaloriesBurned",
                workoutMetrics.getFormattedCalories()
        );

        Log.i(
                TAG,
                "QUEST_METRICS durationMs=" +
                        workoutMetrics.getTotalDurationMillis() +
                        " estKcal=" +
                        workoutMetrics.getFormattedCalories()
        );
    }

    private void setOptionalCompletionText(
            String idName,
            String value) {

        int viewId = getResources().getIdentifier(
                idName,
                "id",
                getPackageName()
        );

        if (viewId == 0) {
            return;
        }

        TextView valueText = findViewById(viewId);

        if (valueText != null) {

            valueText.setText(value);
        }
    }

    private void showCompletionWhenPortrait() {

        if (workoutStage != ExerciseStage.COMPLETE ||
                completionCardShown ||
                isDestroyed()) {
            return;
        }

        if (getResources().getConfiguration().orientation !=
                Configuration.ORIENTATION_PORTRAIT) {
            return;
        }

        completionCardShown = true;

        completionPanel.setAlpha(0f);
        completionPanel.setScaleX(0.92f);
        completionPanel.setScaleY(0.92f);

        completionPanel.setVisibility(View.VISIBLE);

        completionPanel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(350)
                .start();

        Log.i(TAG, "COMPLETION_CARD_SHOWN");
    }

    private void returnToHome() {

        if (workoutStage == ExerciseStage.COMPLETE) {

            finish();
        }
    }

    // =====================================
    // CAMERA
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

        analysis.setAnalyzer(cameraExecutor, image -> {

            try {

                if (!activityResumed ||
                        cameraProcessingEnded ||
                        posemarker == null) {
                    return;
                }

                Bitmap bitmap = image.toBitmap();

                MPImage mpImage =
                        new BitmapImageBuilder(bitmap).build();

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

                if (!cameraProcessingEnded) {

                    Log.e(TAG, "Frame processing failed", e);
                }

            } finally {

                image.close();
            }
        });

        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);

        future.addListener(() -> {

            try {

                if (cameraProcessingEnded ||
                        isFinishing() ||
                        isDestroyed()) {
                    return;
                }

                cameraProvider = future.get();

                cameraProvider.unbindAll();

                cameraProvider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis
                );

            } catch (Exception e) {

                Log.e(TAG, "Camera binding failed", e);
            }

        }, ContextCompat.getMainExecutor(this));
    }

    private void stopCameraProcessing() {

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        if (cameraProvider != null) {

            cameraProvider.unbindAll();
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode != CAMERA_PERMISSION) {
            return;
        }

        if (grantResults.length > 0 &&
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
    protected void onResume() {

        super.onResume();

        if (workoutStage == ExerciseStage.COMPLETE ||
                cameraProcessingEnded ||
                isFinishing()) {

            return;
        }

        beginCalorieSession();

        activityResumed = true;

        motionTimer.reset();

        if (workoutStage == ExerciseStage.REST) {

            restHandler.removeCallbacks(restTicker);
            restHandler.post(restTicker);
        }

        if (waitingForLandscape && isLandscape()) {

            skeletonOverlay.post(
                    this::beginPushUpPositioning
            );
        }
    }

    @Override
    protected void onPause() {

        activityResumed = false;

        restHandler.removeCallbacks(restTicker);

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        if (workoutStage == ExerciseStage.PLANK) {

            pausePlankTracking();
        }

        clearBadFormHold();

        endCalorieSession();

        super.onPause();
    }

    @Override
    protected void onDestroy() {

        activityResumed = false;
        cameraProcessingEnded = true;

        motionTimer.reset();

        endCalorieSession();

        restHandler.removeCallbacks(restTicker);

        stopCameraProcessing();

        if (posemarker != null) {

            posemarker.close();
            posemarker = null;
        }

        if (cameraExecutor != null) {

            cameraExecutor.shutdown();
        }

        super.onDestroy();
    }

    // =====================================
    // REUSABLE ACTIVE MOVEMENT TIMER
    // =====================================

    static final class ActiveMotionTimer {

        private static final long MOTION_WINDOW_MS = 2000L;

        private static final long MAX_FRAME_GAP_MS = 1000L;

        private static final double MIN_ANGLE_CHANGE = 9.0;

        private final WorkoutMetrics metrics;

        private final ArrayDeque<MotionSample> pendingFrames =
                new ArrayDeque<>();

        private String currentExercise;

        ActiveMotionTimer(WorkoutMetrics metrics) {

            this.metrics = metrics;
        }

        private static final class MotionSample {

            final long timestamp;
            final double angle;

            MotionSample(long timestamp, double angle) {

                this.timestamp = timestamp;
                this.angle = angle;
            }
        }

        void update(
                String exercise,
                List<NormalizedLandmark> landmarks,
                long now,
                boolean goodForm,
                boolean newRep) {

            if (!goodForm || landmarks == null) {

                reset();
                return;
            }

            if (!exercise.equals(currentExercise)) {

                reset();
                currentExercise = exercise;
            }

            double angle = getExerciseAngle(
                    exercise,
                    landmarks
            );

            if (!Double.isFinite(angle)) {

                reset();
                return;
            }

            MotionSample last = pendingFrames.peekLast();

            if (last != null) {

                long gap = now - last.timestamp;

                if (gap <= 0L) {
                    return;
                }

                if (gap > MAX_FRAME_GAP_MS) {

                    pendingFrames.clear();
                }
            }

            MotionSample current =
                    new MotionSample(now, angle);

            pendingFrames.addLast(current);

            // Retain only a short observation window.

            while (pendingFrames.size() > 1 &&
                    now - pendingFrames.peekFirst().timestamp
                            > MOTION_WINDOW_MS) {

                pendingFrames.removeFirst();
            }

            MotionSample first = pendingFrames.peekFirst();

            boolean movementConfirmed =
                    first != null &&
                            Math.abs(angle - first.angle)
                                    >= MIN_ANGLE_CHANGE;

            if ((movementConfirmed || newRep) &&
                    pendingFrames.size() >= 2) {

                // Credit the observed interval only after
                // detecting movement or a verified repetition.

                metrics.stopExercise(exercise);

                for (MotionSample sample : pendingFrames) {

                    metrics.recordFrame(
                            exercise,
                            sample.timestamp,
                            true
                    );
                }

                metrics.stopExercise(exercise);

                // Retain the final observation as the
                // starting point of the next interval.

                pendingFrames.clear();
                pendingFrames.addLast(current);
            }
        }

        void reset() {

            if (currentExercise != null) {

                metrics.stopExercise(currentExercise);
            }

            currentExercise = null;

            pendingFrames.clear();
        }

        private static double getExerciseAngle(
                String exercise,
                List<NormalizedLandmark> landmarks) {

            if (FreestyleRecords.SQUATS.equals(exercise)) {

                if (landmarks.size() <= 28) {
                    return Double.NaN;
                }

                double left = jointAngle(
                        landmarks.get(23),
                        landmarks.get(25),
                        landmarks.get(27)
                );

                double right = jointAngle(
                        landmarks.get(24),
                        landmarks.get(26),
                        landmarks.get(28)
                );

                if (!Double.isFinite(left) ||
                        !Double.isFinite(right)) {
                    return Double.NaN;
                }

                return (left + right) / 2.0;
            }

            if (FreestyleRecords.PUSHUPS.equals(exercise)) {

                if (landmarks.size() <= 15) {
                    return Double.NaN;
                }

                return jointAngle(
                        landmarks.get(11),
                        landmarks.get(13),
                        landmarks.get(15)
                );
            }

            return Double.NaN;
        }

        private static double jointAngle(
                NormalizedLandmark a,
                NormalizedLandmark b,
                NormalizedLandmark c) {

            double ux = a.x() - b.x();
            double uy = a.y() - b.y();

            double vx = c.x() - b.x();
            double vy = c.y() - b.y();

            double length =
                    Math.hypot(ux, uy) *
                            Math.hypot(vx, vy);

            if (!Double.isFinite(length) ||
                    length < 0.00001) {

                return Double.NaN;
            }

            double cosine =
                    (ux * vx + uy * vy) / length;

            cosine = Math.max(
                    -1.0,
                    Math.min(1.0, cosine)
            );

            return Math.toDegrees(
                    Math.acos(cosine)
            );
        }
    }
}
