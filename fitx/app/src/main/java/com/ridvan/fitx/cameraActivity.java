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
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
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
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class cameraActivity extends AppCompatActivity {

    private static final String TAG = "FitXCamera";

    private static final int CAMERA_PERMISSION = 101;

    private static final long SQUAT_READY_DELAY = 1500L;
    private static final long TRACKING_GRACE_MS = 700L;
    private static final long BAD_FORM_HOLD_MS = 1500L;
    private static final long BAD_FORM_COOLDOWN_MS = 5000L;

    private static final long REST_MANDATORY_MS =
            FitXPreferences.MINIMUM_REST_SECONDS * 1000L;

    private static final long REST_TICK_MS = 100L;

    private static final int[] SQUAT_LANDMARKS = {
            11, 12, 23, 24, 25, 26, 27, 28
    };

    // =====================================
    // WORKOUT SESSION
    // =====================================

    private WorkoutPlanManager.DailyPlan dailyPlan;
    private WorkoutSessionManager workoutSession;

    private boolean maintenanceMode = false;

    private ExerciseStage workoutStage =
            ExerciseStage.SQUAT;

    private boolean sessionFinished = false;
    private boolean completionCardShown = false;
    private String workoutUserUid;

    // =====================================
    // WORKOUT METRICS
    // =====================================

    private WorkoutMetrics workoutMetrics;

    private ActiveMotionTimer motionTimer;
    private long calorieSessionId = 0L;

    // =====================================
    // EXERCISE DETECTORS
    // =====================================

    private final SquatDetector squatDetector =
            new SquatDetector();

    private final PushUpDetector pushUpDetector =
            new PushUpDetector();

    private final KneePushUpDetector kneePushUpDetector =
            new KneePushUpDetector();

    private final PlankDetector plankDetector =
            new PlankDetector();

    // =====================================
    // CAMERA
    // =====================================

    private PoseLandmarker posemarker;
    private ExecutorService cameraExecutor;

    private Preview cameraPreview;
    private ImageAnalysis cameraAnalysis;
    private ProcessCameraProvider cameraProvider;

    private volatile boolean activityResumed = false;
    private volatile boolean cameraProcessingEnded = false;

    private volatile long acceptFramesAfter = 0L;
    private long lastProcessedTimestamp = -1L;

    // =====================================
    // CAMERA UI
    // =====================================

    private TextView bodyStatus;
    private TextView repCounter;
    private TextView workoutModeLabel;

    private View workoutCounterPanel;

    private ProgressBar exerciseProgressBar;
    private SkeletonOverlayView skeletonOverlay;

    private Button maintenanceStopButton;
    private TextView maintenanceStopHint;

    // =====================================
    // VOICE GUIDANCE
    // =====================================

    private VoiceAssistant voiceAssistant;

    // Begin should be spoken only once per set.

    private boolean beginSpoken = false;

    // =====================================
    // REST UI
    // =====================================

    private View restPanel;
    private TextView restCountdown;
    private TextView restHint;

    private ProgressBar restProgress;
    private Button skipRestButton;

    private long restTotalMs =
            FitXPreferences.DEFAULT_REST_SECONDS * 1000L;

    private long restStartedAt = 0L;

    // =====================================
    // COMPLETION UI
    // =====================================

    private View completionPanel;

    private TextView completionIcon;
    private TextView completionTitle;
    private TextView completionXp;
    private TextView completionXpCaption;
    private TextView completionSummary;
    private TextView completionNote;

    private Button returnHomeButton;

    // =====================================
    // SQUAT READINESS
    // =====================================

    private long squatReadySince = 0L;
    private long squatMissingSince = 0L;

    private boolean squatSessionReady = false;
    private boolean squatLossConfirmed = false;

    // =====================================
    // PLANK STATE
    // =====================================

    private boolean plankHasStarted = false;

    // =====================================
    // ORIENTATION
    // =====================================

    private volatile boolean waitingForOrientation = false;
    private boolean landscapeRequired = false;

    // =====================================
    // POSTURE WARNINGS
    // =====================================

    private ExerciseStage warningStage = null;

    private long badFormSince = 0L;
    private long lastBadFormSpokenAt = 0L;

    // =====================================
    // HANDLERS
    // =====================================

    private final Handler restHandler =
            new Handler(Looper.getMainLooper());

    private final Handler sessionHandler =
            new Handler(Looper.getMainLooper());

    // =====================================
    // REST TICKER
    // =====================================

    private final Runnable restTicker = new Runnable() {

        @Override
        public void run() {

            if (!activityResumed ||
                    sessionFinished ||
                    workoutStage != ExerciseStage.REST) {
                return;
            }

            if (checkExpiredWorkout()) {
                return;
            }

            long elapsed =
                    SystemClock.elapsedRealtime() - restStartedAt;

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
    // MIDNIGHT RESET CHECK
    // =====================================

    private final Runnable sessionTicker = new Runnable() {

        @Override
        public void run() {

            if (!activityResumed || sessionFinished) {
                return;
            }

            if (checkExpiredWorkout()) {
                return;
            }

            sessionHandler.postDelayed(this, 1000L);
        }
    };

    // =====================================
    // ACTIVITY INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            finish();

            return;
        }

        workoutUserUid = user.getUid();

        workoutMetrics = new WorkoutMetrics();

        motionTimer = new ActiveMotionTimer(workoutMetrics);

        configureWindow();

        setContentView(R.layout.activity_camera);

        bindViews();

        if (DailyQuestProgress.isCompletedToday(this)) {

            Toast.makeText(
                    this,
                    "Today's Daily Quest is complete",
                    Toast.LENGTH_SHORT
            ).show();

            finish();
            return;
        }

        // Recover a previously completed maintenance quest.

        try {

            DailyQuestProgress.recoverMaintenanceReward(this);

            if (DailyQuestProgress.isCompletedToday(this)) {

                Toast.makeText(
                        this,
                        "Today's Daily Quest is complete",
                        Toast.LENGTH_SHORT
                ).show();

                finish();
                return;
            }

            dailyPlan =
                    WorkoutPlanManager.startDailyPlan(this);

            if (!dailyPlan.canStart()) {

                Toast.makeText(
                        this,
                        "Please reassess your fitness ability",
                        Toast.LENGTH_LONG
                ).show();

                finish();
                return;
            }

            workoutSession =
                    new WorkoutSessionManager(this, dailyPlan);

        } catch (RuntimeException exception) {

            Log.e(
                    TAG,
                    "Unable to initialize workout",
                    exception
            );

            Toast.makeText(
                    this,
                    "Unable to start Daily Quest",
                    Toast.LENGTH_LONG
            ).show();

            finish();
            return;
        }

        maintenanceMode =
                workoutSession.isMaintenance();

        configureWorkoutMode();
        configureDetectors();
        configureBackNavigation();

        voiceAssistant = new VoiceAssistant(this);
        voiceAssistant.initialize();

        cameraExecutor =
                Executors.newSingleThreadExecutor();

        restTotalMs =
                FitXPreferences.getRestDurationSeconds(this)
                        * 1000L;

        restProgress.setMax((int) restTotalMs);

        if (workoutSession.isFinished()) {

            completeWorkout(false);
            return;
        }

        prepareCurrentExercise();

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
    private boolean isCurrentWorkoutUser() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && workoutUserUid != null
                && workoutUserUid.equals(user.getUid());
    }

    private void abortAccountChangedWorkout() {

        sessionFinished = true;

        cameraProcessingEnded = true;

        activityResumed = false;

        restHandler.removeCallbacksAndMessages(null);

        sessionHandler.removeCallbacksAndMessages(null);

        endCalorieSession();

        finish();
    }
    // =====================================
    // WINDOW CONFIGURATION
    // =====================================

    private void configureWindow() {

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

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );
    }

    // =====================================
    // BIND XML VIEWS
    // =====================================

    private void bindViews() {

        bodyStatus = findViewById(R.id.CHECK);
        repCounter = findViewById(R.id.repCounter);

        workoutModeLabel =
                findViewById(R.id.workoutModeLabel);

        workoutCounterPanel =
                findViewById(R.id.workoutCounterPanel);

        exerciseProgressBar =
                findViewById(R.id.exerciseProgressBar);

        skeletonOverlay =
                findViewById(R.id.skeletonOverlay);

        maintenanceStopButton =
                findViewById(R.id.maintenanceStopButton);

        maintenanceStopHint =
                findViewById(R.id.maintenanceStopHint);

        // Rest views.

        restPanel = findViewById(R.id.restPanel);
        restCountdown = findViewById(R.id.restCountdown);
        restHint = findViewById(R.id.restHint);

        restProgress = findViewById(R.id.restProgress);
        skipRestButton = findViewById(R.id.skipRestButton);

        // Completion views.

        completionPanel = findViewById(R.id.completionPanel);

        completionIcon = findViewById(R.id.completionIcon);
        completionTitle = findViewById(R.id.completionTitle);
        completionXp = findViewById(R.id.completionXp);

        completionXpCaption =
                findViewById(R.id.completionXpCaption);

        completionSummary =
                findViewById(R.id.completionSummary);

        completionNote =
                findViewById(R.id.completionNote);

        returnHomeButton =
                findViewById(R.id.returnHomeButton);

        restPanel.setVisibility(View.GONE);
        completionPanel.setVisibility(View.GONE);

        maintenanceStopButton.setVisibility(View.GONE);
        maintenanceStopHint.setVisibility(View.GONE);

        skipRestButton.setEnabled(false);

        skipRestButton.setOnClickListener(
                view -> skipRest()
        );

        maintenanceStopButton.setOnClickListener(
                view -> stopMaintenanceExercise()
        );

        returnHomeButton.setOnClickListener(
                view -> finish()
        );
    }

    // =====================================
    // WORKOUT MODE
    // =====================================

    private void configureWorkoutMode() {

        workoutModeLabel.setText(

                maintenanceMode
                        ? "MAINTENANCE MODE"
                        : "DAILY QUEST"
        );

        updateMaintenanceButton();
    }

    private void configureDetectors() {

        // WorkoutSessionManager controls the targets.

        squatDetector.setUnlimitedMode(true);
        pushUpDetector.setUnlimitedMode(true);
        kneePushUpDetector.setUnlimitedMode(true);
        plankDetector.setUnlimitedMode(true);
    }

    // =====================================
    // BACK NAVIGATION
    // =====================================

    private void configureBackNavigation() {

        getOnBackPressedDispatcher().addCallback(

                this,

                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        if (sessionFinished) {

                            finish();
                            return;
                        }

                        if (maintenanceMode) {

                            workoutSession.endMaintenanceSession();

                            completeWorkout(false);

                        } else {

                            showExitConfirmation();
                        }
                    }
                }
        );
    }

    private void showExitConfirmation() {

        new androidx.appcompat.app.AlertDialog.Builder(this)

                .setTitle("End workout?")

                .setMessage(
                        "Your Daily Quest is not complete. "
                                + "Unfinished regular workout progress "
                                + "will not carry over."
                )

                .setNegativeButton(
                        "Continue",
                        (dialog, which) -> dialog.dismiss()
                )

                .setPositiveButton(
                        "End Workout",
                        (dialog, which) -> completeWorkout(false)
                )

                .show();
    }

    // =====================================
    // VOICE HELPERS
    // =====================================

    private void speak(String message) {

        if (voiceAssistant != null) {

            voiceAssistant.speak(message);
        }
    }

    private void speakAfterCurrent(String message) {

        if (voiceAssistant != null) {

            voiceAssistant.speakAfterCurrent(message);
        }
    }

    private void announceBegin() {

        if (beginSpoken || sessionFinished) {
            return;
        }

        beginSpoken = true;

        speak("Begin.");
    }

    private void announceRep(int count) {

        if (count > 0 && !sessionFinished) {

            speak(numberToSpeech(count));
        }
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
    // CALORIE SESSION COORDINATION
    // =====================================

    private void beginCalorieSession() {

        if (calorieSessionId == 0L && !sessionFinished) {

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
    // FRAME TRANSITION PROTECTION
    // =====================================

    private void rejectPreviousFrames() {

        acceptFramesAfter =
                SystemClock.elapsedRealtimeNanos()
                        / 1_000_000L;
    }

    // =====================================
    // PREPARE CURRENT EXERCISE
    // =====================================

    private void prepareCurrentExercise() {

        if (sessionFinished || workoutSession == null) {
            return;
        }

        if (checkExpiredWorkout()) {
            return;
        }

        if (workoutSession.isFinished()) {

            completeWorkout(false);
            return;
        }

        rejectPreviousFrames();

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        clearBadFormHold();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        restPanel.setVisibility(View.GONE);
        workoutCounterPanel.setVisibility(View.VISIBLE);

        WorkoutPlanManager.ExercisePlan exercise =
                workoutSession.currentExercise();

        if (exercise == null) {

            completeWorkout(false);
            return;
        }

        landscapeRequired =
                exercise.variation !=
                        WorkoutPlanManager.Variation.SQUATS;

        waitingForOrientation = true;

        // Preparation messages are visual only.

        bodyStatus.setText(
                "Preparing " + exercise.getDisplayName()
        );

        if (landscapeRequired) {

            setRequestedOrientation(
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            );

        } else {

            setRequestedOrientation(
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            );
        }

        updateCounter();
        updateMaintenanceButton();

        skeletonOverlay.post(
                this::beginExerciseWhenOriented
        );
    }

    // =====================================
    // BEGIN EXERCISE WHEN ORIENTED
    // =====================================

    private void beginExerciseWhenOriented() {

        if (sessionFinished ||
                !waitingForOrientation ||
                workoutSession == null) {
            return;
        }

        if (landscapeRequired != isLandscape()) {
            return;
        }

        waitingForOrientation = false;

        rejectPreviousFrames();

        updateCameraTargetRotation();
        updateOverlayRotation();

        workoutSession.resetDetectorBaseline();

        motionTimer.reset();
        clearBadFormHold();

        // Allow one Begin announcement for the new set.

        beginSpoken = false;

        WorkoutPlanManager.ExercisePlan exercise =
                workoutSession.currentExercise();

        if (exercise == null) {

            completeWorkout(false);
            return;
        }

        switch (exercise.variation) {

            case SQUATS:

                beginSquatStage();
                break;

            case STANDARD_PUSHUPS:
            case KNEE_PUSHUPS:

                beginPushupStage();
                break;

            case PLANK:

                beginPlankStage();
                break;

            default:

                completeWorkout(false);
                return;
        }

        updateCounter();
        updateMaintenanceButton();
    }

    // =====================================
    // BEGIN SQUAT SET
    // =====================================

    private void beginSquatStage() {

        workoutStage = ExerciseStage.SQUAT;

        squatDetector.reset();

        squatReadySince = 0L;
        squatMissingSince = 0L;

        squatSessionReady = false;
        squatLossConfirmed = false;

        skeletonOverlay.setLeftSideOnly(false);
        skeletonOverlay.setPlankMode(false);

        skeletonOverlay.setCorrectForm(false);
        skeletonOverlay.setLandmarks(null);

        bodyStatus.setText("Stand upright");

        // No spoken exercise name or set number.
    }

    // =====================================
    // BEGIN PUSH-UP SET
    // =====================================

    private void beginPushupStage() {

        workoutStage = ExerciseStage.PUSH_UP_POSITIONING;

        pushUpDetector.reset();
        kneePushUpDetector.reset();

        skeletonOverlay.setLeftSideOnly(true);
        skeletonOverlay.setPlankMode(false);

        skeletonOverlay.setCorrectForm(false);
        skeletonOverlay.setLandmarks(null);

        bodyStatus.setText(

                workoutSession.isKneePushup()

                        ? "Get into knee push-up position"

                        : "Get into push-up position"
        );

        // No spoken orientation or positioning instructions.
    }

    // =====================================
    // BEGIN PLANK SET
    // =====================================

    private void beginPlankStage() {

        workoutStage = ExerciseStage.PLANK;

        plankDetector.reset();

        plankHasStarted = false;

        skeletonOverlay.setLeftSideOnly(true);
        skeletonOverlay.setPlankMode(true);

        skeletonOverlay.setCorrectForm(false);
        skeletonOverlay.setLandmarks(null);

        bodyStatus.setText("Get into plank position");

        // Wait for verified readiness before speaking.
    }

    // =====================================
    // WORKOUT COUNTER
    // =====================================

    private void updateCounter() {

        if (workoutSession == null) {
            return;
        }

        repCounter.setText(
                workoutSession.getCounterText()
        );

        int target =
                workoutSession.getCurrentTarget();

        int current =
                workoutSession.getCurrentProgress();

        exerciseProgressBar.setMax(
                Math.max(1, target)
        );

        exerciseProgressBar.setProgress(
                Math.min(current, Math.max(1, target))
        );
    }

    // =====================================
    // MAINTENANCE STOP BUTTON
    // =====================================

    private void updateMaintenanceButton() {

        boolean visible =

                maintenanceMode &&
                        !sessionFinished &&
                        !waitingForOrientation &&
                        workoutStage != ExerciseStage.REST &&
                        workoutStage != ExerciseStage.COMPLETE;

        maintenanceStopButton.setVisibility(
                visible ? View.VISIBLE : View.GONE
        );

        maintenanceStopHint.setVisibility(
                visible ? View.VISIBLE : View.GONE
        );

        maintenanceStopButton.setEnabled(visible);

        if (visible && workoutSession != null) {

            maintenanceStopHint.setText(

                    workoutSession.isPlank()

                            ? "Stop to view workout summary"

                            : "Stop to continue to the next exercise"
            );
        }
    }

    private void stopMaintenanceExercise() {

        if (!maintenanceMode ||
                sessionFinished ||
                waitingForOrientation ||
                workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {
            return;
        }

        if (checkExpiredWorkout()) {
            return;
        }

        maintenanceStopButton.setEnabled(false);

        advanceWorkout();
    }

    // =====================================
    // ADVANCE WORKOUT
    // =====================================

    private void advanceWorkout() {

        if (sessionFinished ||
                workoutSession == null ||
                waitingForOrientation ||
                workoutStage == ExerciseStage.REST) {
            return;
        }

        if (checkExpiredWorkout()) {
            return;
        }

        rejectPreviousFrames();

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        boolean advanced;

        if (maintenanceMode) {

            advanced =
                    workoutSession.stopCurrentExercise();

        } else {

            advanced =
                    workoutSession.finishCurrentSet();
        }

        if (!advanced) {

            updateMaintenanceButton();
            return;
        }

        if (workoutSession.isFinished()) {

            completeWorkout(false);
            return;
        }

        startRest();
    }

    private void checkCurrentTarget() {

        if (workoutSession.isCurrentTargetComplete()) {

            advanceWorkout();
        }
    }

    // =====================================
    // MIDNIGHT EXPIRATION
    // =====================================

    private boolean checkExpiredWorkout() {

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return true;
        }

        if (sessionFinished || workoutSession == null) {

            return false;
        }

        if (workoutSession.isExpired()) {

            completeWorkout(true);

            return true;
        }

        return false;
    }

    // =====================================
    // INITIALIZE CAMERA
    // =====================================

    private void initializeCamera() {

        if (sessionFinished || posemarker != null) {
            return;
        }

        try {

            setupPoseLandmarker();
            startCamera();

        } catch (Exception exception) {

            Log.e(
                    TAG,
                    "Camera initialization failed",
                    exception
            );

            Toast.makeText(
                    this,
                    "Unable to initialize camera",
                    Toast.LENGTH_LONG
            ).show();

            completeWorkout(false);
        }
    }

    // =====================================
    // MEDIAPIPE
    // =====================================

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

                            if (!activityResumed ||
                                    cameraProcessingEnded) {
                                return;
                            }

                            long timestamp = result.timestampMs();

                            if (timestamp < acceptFramesAfter) {
                                return;
                            }

                            List<NormalizedLandmark> landmarks =
                                    result.landmarks().isEmpty()

                                            ? null

                                            : result.landmarks().get(0);

                            runOnUiThread(() ->
                                    handlePoseResult(
                                            landmarks,
                                            timestamp
                                    )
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
                PoseLandmarker.createFromOptions(
                        this,
                        options
                );
    }

    // =====================================
    // HANDLE CAMERA RESULT
    // =====================================

    private void handlePoseResult(
            List<NormalizedLandmark> landmarks,
            long timestamp) {
        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (!activityResumed ||
                cameraProcessingEnded ||
                sessionFinished ||
                workoutSession == null) {
            return;
        }

        if (timestamp < acceptFramesAfter ||
                timestamp <= lastProcessedTimestamp) {
            return;
        }

        lastProcessedTimestamp = timestamp;

        if (checkExpiredWorkout()) {
            return;
        }

        if (waitingForOrientation ||
                workoutStage == ExerciseStage.REST ||
                workoutStage == ExerciseStage.COMPLETE) {

            motionTimer.reset();

            skeletonOverlay.setLandmarks(null);
            return;
        }

        if (landscapeRequired != isLandscape()) {

            pauseCurrentTracking();

            bodyStatus.setText(
                    "Return phone to workout orientation"
            );

            return;
        }

        if (landmarks == null || landmarks.isEmpty()) {

            onPoseLost();
            return;
        }

        try {

            processPose(landmarks, timestamp);

        } catch (RuntimeException exception) {

            Log.e(
                    TAG,
                    "Workout processing failed",
                    exception
            );

            Toast.makeText(
                    this,
                    "Workout interrupted. Saved progress has been retained.",
                    Toast.LENGTH_LONG
            ).show();

            completeWorkout(false);
        }
    }

    // =====================================
    // POSE PROCESSING
    // =====================================

    private void processPose(
            List<NormalizedLandmark> landmarks,
            long timestamp) {

        switch (workoutStage) {

            case SQUAT:

                if (!areSquatLandmarksVisible(landmarks)) {

                    onSquatTrackingMissing();
                    return;
                }

                handleSquat(landmarks, timestamp);
                break;

            case PUSH_UP_POSITIONING:
            case PUSH_UP:

                skeletonOverlay.setLandmarks(landmarks);

                processPushup(landmarks, timestamp);
                break;

            case PLANK:

                skeletonOverlay.setLandmarks(landmarks);

                processPlank(landmarks, timestamp);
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

            NormalizedLandmark point =
                    landmarks.get(index);

            if (!Float.isFinite(point.x()) ||
                    !Float.isFinite(point.y())) {
                return false;
            }

            if (point.x() < -0.05f ||
                    point.x() > 1.05f ||
                    point.y() < -0.05f ||
                    point.y() > 1.05f) {
                return false;
            }
        }

        return true;
    }

    // =====================================
    // SQUAT DETECTION
    // =====================================

    private void handleSquat(
            List<NormalizedLandmark> landmarks,
            long timestamp) {

        long now = SystemClock.elapsedRealtime();

        squatMissingSince = 0L;
        squatLossConfirmed = false;

        skeletonOverlay.setLandmarks(landmarks);

        ExerciseResult result =
                squatDetector.detect(landmarks);

        skeletonOverlay.setCorrectForm(
                result.correctForm
        );

        // Initial readiness confirmation.

        if (!squatSessionReady) {

            motionTimer.reset();

            if (squatDetector.isReady()) {

                if (squatReadySince == 0L) {

                    squatReadySince = now;
                }

                bodyStatus.setText("Body detected");

                if (now - squatReadySince >= SQUAT_READY_DELAY) {

                    squatDetector.reset();

                    workoutSession.resetDetectorBaseline();

                    squatSessionReady = true;
                    squatReadySince = 0L;

                    bodyStatus.setText("Begin");

                    announceBegin();
                }

            } else {

                squatReadySince = 0L;

                bodyStatus.setText("Stand upright");
            }

            return;
        }

        // Record active movement only.

        motionTimer.update(

                FreestyleRecords.SQUATS,

                landmarks,

                timestamp,

                result.correctForm || result.newRep,

                result.newRep
        );

        // Warn only after sustained incorrect posture.

        warnForSustainedBadForm(
                !result.correctForm && !result.newRep
        );

        if (result.newRep) {

            int accepted =
                    workoutSession.acceptDetectorCount(
                            result.count
                    );

            if (accepted > 0) {

                updateCounter();

                int current =
                        workoutSession.getCurrentProgress();

                bodyStatus.setText(
                        "Rep counted"
                );

                announceRep(current);

                checkCurrentTarget();
            }

        } else if (result.correctForm) {

            bodyStatus.setText("Keep going");

        } else {

            bodyStatus.setText("Correct your posture");
        }
    }

    // =====================================
    // PUSH-UP DETECTION
    // =====================================

    private void processPushup(
            List<NormalizedLandmark> landmarks,
            long timestamp) {

        // Both detectors share the same result API.
        // KneePushUpDetector extends PushUpDetector.

        PushUpDetector detector =
                workoutSession.isKneePushup()

                        ? kneePushUpDetector

                        : pushUpDetector;

        PushUpDetector.Result result =
                detector.update(
                        landmarks,
                        timestamp
                );

        boolean goodForm =

                landmarks != null &&

                        result.green &&

                        !result.paused;

        skeletonOverlay.setCorrectForm(goodForm);

        // Begin is announced once per set,
        // not every time tracking recovers.

        if (result.becameReady) {

            workoutStage = ExerciseStage.PUSH_UP;

            clearBadFormHold();

            bodyStatus.setText("Begin");

            announceBegin();
        }

        motionTimer.update(

                FreestyleRecords.PUSHUPS,

                landmarks,

                timestamp,

                workoutStage == ExerciseStage.PUSH_UP &&
                        landmarks != null &&
                        (goodForm || result.newRep),

                result.newRep
        );

        // Show positioning guidance without speaking.

        if (landmarks == null) {

            bodyStatus.setText(
                    R.string.no_body_detected
            );

            clearBadFormHold();

        } else if (!goodForm) {

            bodyStatus.setText(

                    workoutSession.isKneePushup()

                            ? "Keep your knees bent and body aligned"

                            : "Keep your legs straight"
            );

        } else if (!result.becameReady) {

            bodyStatus.setText("Keep going");
        }

        warnForSustainedBadForm(

                workoutStage == ExerciseStage.PUSH_UP &&

                        landmarks != null &&

                        !goodForm
        );

        if (result.newRep) {

            int accepted =
                    workoutSession.acceptDetectorCount(
                            result.reps
                    );

            if (accepted > 0) {

                updateCounter();

                int current =
                        workoutSession.getCurrentProgress();

                bodyStatus.setText("Rep counted");

                announceRep(current);

                checkCurrentTarget();
            }
        }
    }

    // =====================================
    // PLANK DETECTION
    // =====================================

    private void processPlank(
            List<NormalizedLandmark> landmarks,
            long timestamp) {

        PlankDetector.Result result =
                plankDetector.update(
                        landmarks,
                        timestamp
                );

        skeletonOverlay.setCorrectForm(
                result.goodForm
        );

        // Accept only newly verified seconds.

        workoutSession.acceptDetectorCount(
                result.elapsedSeconds
        );

        // Record cumulative session time across all sets.

        workoutMetrics.recordPlankSeconds(
                workoutSession.getSessionPlankSeconds()
        );

        updateCounter();

        if (result.startedNow || result.running) {

            plankHasStarted = true;
        }

        warnForSustainedBadForm(

                plankHasStarted &&

                        result.bodyVisible &&

                        !result.goodForm
        );

        if (!result.bodyVisible) {

            skeletonOverlay.setLandmarks(null);
            skeletonOverlay.setCorrectForm(false);

            clearBadFormHold();

            bodyStatus.setText("No body detected");

        } else if (result.startedNow) {

            bodyStatus.setText("Hold");

            announceBegin();

        } else if (result.running) {

            bodyStatus.setText("Hold");

        } else if (!result.goodForm) {

            bodyStatus.setText("Correct your posture");

        } else {

            bodyStatus.setText("Hold position");
        }

        checkCurrentTarget();
    }

    // =====================================
    // TRACKING LOSS
    // =====================================

    private void onPoseLost() {

        motionTimer.reset();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        clearBadFormHold();

        if (sessionFinished ||
                waitingForOrientation ||
                workoutStage == ExerciseStage.REST) {
            return;
        }

        switch (workoutStage) {

            case SQUAT:

                onSquatTrackingMissing();
                break;

            case PUSH_UP:
            case PUSH_UP_POSITIONING:

                processPushup(
                        null,
                        SystemClock.elapsedRealtime()
                );

                break;

            case PLANK:

                pausePlankTracking();

                bodyStatus.setText("No body detected");
                break;

            default:

                break;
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

            squatReadySince = 0L;

            squatDetector.onTrackingLost();

            Log.d(TAG, "SQUAT_TRACKING_LOST");
        }
    }

    // =====================================
    // PAUSE PLANK
    // =====================================

    private void pausePlankTracking() {

        if (workoutStage != ExerciseStage.PLANK ||
                workoutSession == null) {
            return;
        }

        plankDetector.update(
                null,
                SystemClock.elapsedRealtime()
        );

        workoutMetrics.recordPlankSeconds(
                workoutSession.getSessionPlankSeconds()
        );
    }

    // =====================================
    // PAUSE CURRENT TRACKING
    // =====================================

    private void pauseCurrentTracking() {

        motionTimer.reset();

        workoutMetrics.stopAllExercises();

        clearBadFormHold();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        if (workoutStage == ExerciseStage.SQUAT) {

            squatDetector.onTrackingLost();

            squatReadySince = 0L;

        } else if (

                workoutStage == ExerciseStage.PUSH_UP ||

                        workoutStage == ExerciseStage.PUSH_UP_POSITIONING) {

            pushUpDetector.pauseForOrientation();

            kneePushUpDetector.pauseForOrientation();

        } else if (workoutStage == ExerciseStage.PLANK) {

            pausePlankTracking();
        }
    }

    // =====================================
    // REST BETWEEN SETS AND EXERCISES
    // =====================================

    private void startRest() {

        if (sessionFinished ||
                workoutSession.isFinished()) {
            return;
        }

        rejectPreviousFrames();

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        restHandler.removeCallbacks(restTicker);

        restTotalMs =
                FitXPreferences.getRestDurationSeconds(this)
                        * 1000L;

        restStartedAt =
                SystemClock.elapsedRealtime();

        workoutStage = ExerciseStage.REST;

        clearBadFormHold();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText("Rest time");

        workoutCounterPanel.setVisibility(View.GONE);

        restPanel.setVisibility(View.VISIBLE);

        restProgress.setMax((int) restTotalMs);
        restProgress.setProgress(0);

        skipRestButton.setEnabled(false);

        updateMaintenanceButton();

        updateRestUi(0L);

        // Keep the essential rest announcement.
        // Queue it after the final repetition.

        speakAfterCurrent("Take your rest.");

        restHandler.post(restTicker);
    }

    // =====================================
    // REST TIMER UI
    // =====================================

    private void updateRestUi(long elapsedMs) {

        long elapsed = Math.max(
                0L,
                Math.min(elapsedMs, restTotalMs)
        );

        long remaining =
                restTotalMs - elapsed;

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

        boolean canSkip =
                elapsed >= REST_MANDATORY_MS;

        skipRestButton.setEnabled(canSkip);

        if (canSkip) {

            skipRestButton.setText("Skip Rest");

        } else {

            long untilSkip =
                    REST_MANDATORY_MS - elapsed;

            int unlockIn =
                    (int) ((untilSkip + 999L) / 1000L);

            skipRestButton.setText(
                    "Skip unlocks in " + unlockIn + "s"
            );
        }

        restHint.setText(

                "Next: " +

                        workoutSession.getNextExerciseLabel()
        );
    }

    // =====================================
    // SKIP REST
    // =====================================

    private void skipRest() {

        if (workoutStage != ExerciseStage.REST ||
                sessionFinished) {
            return;
        }

        long elapsed =
                SystemClock.elapsedRealtime() - restStartedAt;

        if (elapsed < REST_MANDATORY_MS) {
            return;
        }

        finishRest(true);
    }

    // =====================================
    // FINISH REST
    // =====================================

    private void finishRest(boolean skipped) {

        if (workoutStage != ExerciseStage.REST ||
                sessionFinished) {
            return;
        }

        if (checkExpiredWorkout()) {
            return;
        }

        restHandler.removeCallbacks(restTicker);

        restPanel.setVisibility(View.GONE);

        skipRestButton.setEnabled(false);

        restStartedAt = 0L;

        Log.i(
                TAG,
                "REST_FINISHED skipped=" + skipped
        );

        // No announcement before the next set.
        // Wait for readiness and then say Begin.

        prepareCurrentExercise();
    }

    // =====================================
    // POSTURE CORRECTION
    // =====================================

    private void clearBadFormHold() {

        badFormSince = 0L;
        warningStage = null;
    }

    private void warnForSustainedBadForm(
            boolean badForm) {

        if (sessionFinished ||
                !beginSpoken ||
                waitingForOrientation ||
                workoutStage == ExerciseStage.REST ||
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

        // Require sustained incorrect posture and
        // a cooldown between spoken corrections.

        if (now - badFormSince >= BAD_FORM_HOLD_MS &&

                (lastBadFormSpokenAt == 0L ||

                        now - lastBadFormSpokenAt >=
                                BAD_FORM_COOLDOWN_MS)) {

            lastBadFormSpokenAt = now;

            speak("Correct your posture.");
        }
    }

    // =====================================
    // WORKOUT COMPLETION
    // =====================================

    private void completeWorkout(boolean expired) {
        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (sessionFinished) {
            return;
        }

        sessionFinished = true;
        cameraProcessingEnded = true;
        waitingForOrientation = false;

        workoutStage = ExerciseStage.COMPLETE;

        rejectPreviousFrames();

        motionTimer.reset();
        workoutMetrics.stopAllExercises();

        clearBadFormHold();

        restHandler.removeCallbacks(restTicker);
        sessionHandler.removeCallbacks(sessionTicker);

        // Preserve cumulative plank duration.

        if (workoutSession != null) {

            workoutMetrics.recordPlankSeconds(
                    workoutSession.getSessionPlankSeconds()
            );
        }

        // Save measured activity, including partial
        // Maintenance Mode sessions.

        if (workoutMetrics.getTotalDurationMillis() > 0L) {

            workoutMetrics.saveSession(
                    this,
                    WorkoutMetrics.MODE_DAILY_QUEST
            );
        }

        stopCameraProcessing();

        endCalorieSession();

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);
        skeletonOverlay.setVisibility(View.GONE);

        restPanel.setVisibility(View.GONE);
        bodyStatus.setVisibility(View.GONE);

        workoutModeLabel.setVisibility(View.GONE);
        workoutCounterPanel.setVisibility(View.GONE);

        maintenanceStopButton.setVisibility(View.GONE);
        maintenanceStopHint.setVisibility(View.GONE);

        int earnedXp = 0;

        boolean questComplete = false;

        // Reward only a verified completed Daily Quest.

        if (!expired &&
                workoutSession != null &&
                workoutSession.isDailyQuestComplete()) {

            try {

                earnedXp =
                        DailyQuestProgress.completeQuest(
                                this,
                                workoutSession
                        );

                questComplete =
                        DailyQuestProgress.isCompletedToday(this);

            } catch (RuntimeException exception) {

                Log.e(
                        TAG,
                        "Unable to finalize quest",
                        exception
                );

                questComplete =
                        DailyQuestProgress.isCompletedToday(this);

                if (questComplete) {

                    earnedXp =
                            DailyQuestProgress.getTodayXp(this);
                }
            }
        }

        configureCompletionSummary(
                questComplete,
                earnedXp,
                expired
        );

        updateCompletionWorkoutMetrics();

        // Short, functional completion announcements.

        if (questComplete) {

            speakAfterCurrent("Workout complete.");

        } else if (maintenanceMode && !expired) {

            speakAfterCurrent("Session complete.");

        } else {

            speakAfterCurrent("Workout ended.");
        }

        Log.i(
                TAG,
                "SESSION_FINISHED questComplete=" +
                        questComplete +
                        " xp=" + earnedXp
        );

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        completionPanel.post(
                this::showCompletionWhenPortrait
        );
    }

    // =====================================
    // COMPLETION SUMMARY
    // =====================================

    private void configureCompletionSummary(
            boolean questComplete,
            int earnedXp,
            boolean expired) {

        if (workoutSession != null) {

            completionSummary.setText(
                    workoutSession.getSummaryText()
            );
        }

        if (questComplete) {

            completionIcon.setText("🏆");

            completionTitle.setText(
                    "Daily Quest Completed!"
            );

            if (earnedXp > 0) {

                completionXp.setText(
                        "+" + earnedXp + " XP"
                );

                int trophyPoints =
                        earnedXp == 25

                                ? TrophyManager.ON_TIME_QUEST_POINTS

                                : TrophyManager.OUTSIDE_QUEST_POINTS;

                completionXpCaption.setText(

                        "+" +

                                TrophyManager.getTrophyLabel(
                                        trophyPoints
                                )
                );

            } else {

                completionXp.setText("QUEST COMPLETE");

                completionXpCaption.setText(
                        "Today's reward already claimed"
                );
            }

        } else if (expired) {

            completionIcon.setText("⏱");

            completionTitle.setText(
                    "Daily Workout Ended"
            );

            completionXp.setText("0 XP");

            completionXpCaption.setText(
                    "Today's workout period has ended"
            );

        } else if (maintenanceMode) {

            completionIcon.setText("✓");

            completionTitle.setText("Workout Summary");

            completionXp.setText("Progress Saved");

            completionXpCaption.setText(
                    "Continue later to earn 25 XP and 1 trophy"
            );

        } else {

            completionIcon.setText("✓");

            completionTitle.setText("Workout Summary");

            completionXp.setText("0 XP");

            completionXpCaption.setText(
                    "Daily Quest not completed"
            );
        }

        completionNote.setText(

                "Rest time excluded. Calories are estimated using a " +

                        String.format(
                                Locale.US,
                                "%.0f",
                                workoutMetrics.getSessionWeightKg()
                        )

                        + " kg reference weight."
        );
    }

    // =====================================
    // COMPLETION METRICS
    // =====================================

    private void updateCompletionWorkoutMetrics() {

        setCompletionText(

                R.id.completionSquatsTime,

                "Squats: " +

                        WorkoutMetrics.formatDuration(
                                workoutMetrics.getDurationMillis(
                                        FreestyleRecords.SQUATS
                                )
                        )
        );

        setCompletionText(

                R.id.completionPushupsTime,

                "Push-ups: " +

                        WorkoutMetrics.formatDuration(
                                workoutMetrics.getDurationMillis(
                                        FreestyleRecords.PUSHUPS
                                )
                        )
        );

        setCompletionText(

                R.id.completionPlankTime,

                "Plank: " +

                        WorkoutMetrics.formatDuration(
                                workoutMetrics.getDurationMillis(
                                        FreestyleRecords.PLANK
                                )
                        )
        );

        setCompletionText(

                R.id.completionExerciseTime,

                WorkoutMetrics.formatDuration(
                        workoutMetrics.getTotalDurationMillis()
                )
        );

        setCompletionText(

                R.id.completionCaloriesBurned,

                workoutMetrics.getFormattedCalories()
        );
    }

    private void setCompletionText(
            int id,
            String value) {

        TextView text = findViewById(id);

        if (text != null) {

            text.setText(value);
        }
    }

    // =====================================
    // DISPLAY COMPLETION SUMMARY
    // =====================================

    private void showCompletionWhenPortrait() {

        if (!sessionFinished ||
                completionCardShown ||
                isDestroyed()) {
            return;
        }

        if (isLandscape()) {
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
                .setDuration(350L)
                .start();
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
    public void onConfigurationChanged(
            Configuration newConfig) {

        super.onConfigurationChanged(newConfig);

        rejectPreviousFrames();

        if (sessionFinished) {

            if (newConfig.orientation ==
                    Configuration.ORIENTATION_PORTRAIT) {

                completionPanel.post(
                        this::showCompletionWhenPortrait
                );
            }

            return;
        }

        pauseCurrentTracking();

        skeletonOverlay.post(() -> {

            if (cameraProcessingEnded ||
                    isDestroyed()) {
                return;
            }

            updateCameraTargetRotation();
            updateOverlayRotation();

            if (waitingForOrientation) {

                beginExerciseWhenOriented();
            }
        });
    }

    private void updateOverlayRotation() {

        int rotation =
                getWindowManager()
                        .getDefaultDisplay()
                        .getRotation();

        skeletonOverlay.setDisplayRotation(rotation);
    }

    private void updateCameraTargetRotation() {

        int rotation =
                getWindowManager()
                        .getDefaultDisplay()
                        .getRotation();

        if (cameraPreview != null) {

            cameraPreview.setTargetRotation(rotation);
        }

        if (cameraAnalysis != null) {

            cameraAnalysis.setTargetRotation(rotation);
        }
    }

    // =====================================
    // CAMERA X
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
                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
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
                        waitingForOrientation ||
                        posemarker == null) {
                    return;
                }

                long timestamp =
                        SystemClock.elapsedRealtimeNanos()
                                / 1_000_000L;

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

                posemarker.detectAsync(
                        mpImage,
                        processing,
                        timestamp
                );

            } catch (Exception exception) {

                if (!cameraProcessingEnded) {

                    Log.e(
                            TAG,
                            "Frame processing failed",
                            exception
                    );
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

            } catch (Exception exception) {

                Log.e(
                        TAG,
                        "Camera binding failed",
                        exception
                );

                Toast.makeText(
                        this,
                        "Unable to open camera",
                        Toast.LENGTH_LONG
                ).show();

                completeWorkout(false);
            }

        }, ContextCompat.getMainExecutor(this));
    }

    // =====================================
    // STOP CAMERA
    // =====================================

    private void stopCameraProcessing() {

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        if (cameraProvider != null) {

            cameraProvider.unbindAll();
        }
    }

    // =====================================
    // CAMERA PERMISSION
    // =====================================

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
    // ACTIVITY RESUME
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();
        if (isFinishing() || isDestroyed()) {

            return;
        }

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (sessionFinished ||
                cameraProcessingEnded ||
                workoutSession == null ||
                isFinishing()) {
            return;
        }

        if (checkExpiredWorkout()) {
            return;
        }

        activityResumed = true;

        rejectPreviousFrames();

        beginCalorieSession();

        motionTimer.reset();

        sessionHandler.removeCallbacks(sessionTicker);

        sessionHandler.post(sessionTicker);

        if (workoutStage == ExerciseStage.REST &&
                !waitingForOrientation) {

            restHandler.removeCallbacks(restTicker);

            restHandler.post(restTicker);
        }

        if (waitingForOrientation) {

            skeletonOverlay.post(
                    this::beginExerciseWhenOriented
            );
        }
    }

    // =====================================
    // ACTIVITY PAUSE
    // =====================================

    @Override
    protected void onPause() {

        activityResumed = false;

        rejectPreviousFrames();

        restHandler.removeCallbacks(restTicker);

        sessionHandler.removeCallbacks(sessionTicker);

        if (!sessionFinished &&
                workoutSession != null) {

            pauseCurrentTracking();
        }

        endCalorieSession();

        // Do not continue speaking when the user
        // leaves the workout screen.

        if (voiceAssistant != null) {

            voiceAssistant.stop();
        }

        super.onPause();
    }

    // =====================================
    // ACTIVITY DESTROY
    // =====================================

    @Override
    protected void onDestroy() {

        activityResumed = false;

        cameraProcessingEnded = true;

        if (motionTimer != null) {

            motionTimer.reset();
        }

        endCalorieSession();

        restHandler.removeCallbacksAndMessages(null);

        sessionHandler.removeCallbacksAndMessages(null);

        stopCameraProcessing();

        PoseLandmarker landmarkerToClose =
                posemarker;

        posemarker = null;

        if (cameraExecutor != null &&
                !cameraExecutor.isShutdown()) {

            cameraExecutor.execute(() -> {

                if (landmarkerToClose != null) {

                    landmarkerToClose.close();
                }
            });

            cameraExecutor.shutdown();

        } else if (landmarkerToClose != null) {

            landmarkerToClose.close();
        }

        // Release the Text-to-Speech engine.

        if (voiceAssistant != null) {

            voiceAssistant.shutdown();
        }

        super.onDestroy();
    }

    // =====================================
    // REUSABLE ACTIVE MOVEMENT TIMER
    //
    // Also used by FreestyleCameraActivity.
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

            double angle =
                    getExerciseAngle(exercise, landmarks);

            if (!Double.isFinite(angle)) {

                reset();
                return;
            }

            MotionSample last =
                    pendingFrames.peekLast();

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

            while (pendingFrames.size() > 1 &&

                    now - pendingFrames.peekFirst().timestamp >
                            MOTION_WINDOW_MS) {

                pendingFrames.removeFirst();
            }

            MotionSample first =
                    pendingFrames.peekFirst();

            boolean movementConfirmed =

                    first != null &&

                            Math.abs(angle - first.angle) >=
                                    MIN_ANGLE_CHANGE;

            if ((movementConfirmed || newRep) &&

                    pendingFrames.size() >= 2) {

                metrics.stopExercise(exercise);

                for (MotionSample sample : pendingFrames) {

                    metrics.recordFrame(
                            exercise,
                            sample.timestamp,
                            true
                    );
                }

                metrics.stopExercise(exercise);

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