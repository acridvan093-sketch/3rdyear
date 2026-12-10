package com.ridvan.fitx;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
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

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class FreestyleCameraActivity extends AppCompatActivity {

    private static final String TAG = "FitXFreestyle";

    public static final String EXTRA_EXERCISE =
            "fitx_freestyle_exercise";

    private static final int CAMERA_PERMISSION = 102;

    private static final long SQUAT_READY_DELAY_MS = 1500L;
    private static final long TRACKING_GRACE_MS = 700L;

    private static final long SET_TIMEOUT_MS = 6000L;
    private static final long BAD_FORM_WARNING_MS = 1500L;
    private static final long WARNING_COOLDOWN_MS = 5000L;
    private static final long STALE_POSE_MS = 1200L;
    private static final long TICK_INTERVAL_MS = 250L;

    private static final double MOVEMENT_ANGLE_DEGREES = 9.0;
    private static final long MIN_MOTION_SAMPLE_MS = 350L;

    private static final int[] SQUAT_LANDMARKS = {
            11, 12, 23, 24, 25, 26, 27, 28
    };

    // =====================================
    // ACCOUNT AND SESSION SECURITY
    // =====================================

    private String workoutUserUid;

    private long sessionStartWallTime;
    private long sessionStartElapsedTime;

    private boolean sessionClockInitialized = false;
    private boolean sessionSecurityFailed = false;

    private String securityFailureReason = "";

    private long lastPersistentCheck = -1L;

    private static final long SECURITY_CHECK_INTERVAL_MS =
            1000L;

    // =====================================
    // WORKOUT METRICS
    // =====================================

    private WorkoutMetrics workoutMetrics;

    private cameraActivity.ActiveMotionTimer motionTimer;

    private long calorieSessionId = 0L;

    // =====================================
    // EXERCISE VARIATION
    // =====================================

    private String exerciseId;
    private String recordExerciseId;

    private boolean kneePushupMode = false;
    private boolean beginSpoken = false;

    private volatile boolean sessionEnded = false;
    private volatile boolean activityResumed = false;

    private int latestPlankSeconds = 0;

    // =====================================
    // DETECTORS
    // =====================================

    private final SquatDetector squatDetector =
            new SquatDetector();

    private PushUpDetector pushUpDetector =
            new PushUpDetector();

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

    private SkeletonOverlayView skeletonOverlay;

    private volatile long acceptFramesAfter = 0L;
    private long lastProcessedTimestamp = -1L;

    // =====================================
    // USER INTERFACE
    // =====================================

    private TextView bodyStatus;
    private TextView counter;
    private TextView sessionTitle;

    private View endWorkoutButton;
    private View summaryPanel;

    private TextView summaryExercise;
    private TextView summaryResult;
    private TextView recordMessage;

    private boolean summaryShown = false;

    // =====================================
    // SQUAT READINESS
    // =====================================

    private boolean squatSessionReady = false;

    private long squatReadySince = 0L;
    private long squatMissingSince = 0L;

    private boolean squatLossConfirmed = false;

    // =====================================
    // CONTINUOUS SET MONITORING
    // =====================================

    private VoiceAssistant voiceAssistant;

    private boolean setStarted = false;

    private long lastMovementAt = 0L;
    private long badFormSince = 0L;
    private long lastPoseAt = 0L;
    private long lastWarningSpokenAt = 0L;
    private long lastMotionSampleAt = 0L;

    private double previousMotionAngle = Double.NaN;

    private boolean motionWarningSpoken = false;
    private boolean currentFormValid = false;
    private boolean bodyTracked = false;

    private final Handler sessionHandler =
            new Handler(Looper.getMainLooper());

    private final Runnable sessionTicker = new Runnable() {

        @Override
        public void run() {

            if (sessionEnded || !activityResumed) {
                return;
            }

            if (checkWorkoutSecurity(false)) {
                return;
            }

            checkSetTimeout(
                    SystemClock.elapsedRealtime()
            );

            if (!sessionEnded && activityResumed) {

                sessionHandler.postDelayed(
                        this,
                        TICK_INTERVAL_MS
                );
            }
        }
    };

    // =====================================
    // INTENT
    // =====================================

    public static Intent createIntent(
            Context context,
            String exerciseId) {

        Intent intent = new Intent(
                context,
                FreestyleCameraActivity.class
        );

        intent.putExtra(
                EXTRA_EXERCISE,
                exerciseId
        );

        return intent;
    }

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(
            Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null ||
                !user.isEmailVerified()) {

            finish();
            return;
        }

        workoutUserUid = user.getUid();

        if (!isCurrentWorkoutUser()) {

            finish();
            return;
        }

        // Validate persistent device time
        // before opening Freestyle Mode.

        TimeSecurityManager.Status timeStatus =
                TimeSecurityManager.validateTime(this);

        if (timeStatus !=
                TimeSecurityManager.Status.VALID) {

            Toast.makeText(
                    this,
                    TimeSecurityManager
                            .getStatusMessage(timeStatus),
                    Toast.LENGTH_LONG
            ).show();

            finish();
            return;
        }

        // Capture the original session clock.
        // These values must not be reset when
        // the activity is paused or resumed.

        sessionStartWallTime =
                System.currentTimeMillis();

        sessionStartElapsedTime =
                SystemClock.elapsedRealtime();

        sessionClockInitialized = true;

        workoutMetrics = new WorkoutMetrics();

        motionTimer =
                new cameraActivity.ActiveMotionTimer(
                        workoutMetrics
                );

        exerciseId =
                getIntent().getStringExtra(
                        EXTRA_EXERCISE
                );

        // Both push-up variations use the same
        // camera and calorie tracking category.

        if (FreestyleRecords.KNEE_PUSHUPS
                .equals(exerciseId)) {

            exerciseId = FreestyleRecords.PUSHUPS;
        }

        if (!isSupportedExercise(exerciseId)) {

            Toast.makeText(
                    this,
                    "Invalid Freestyle exercise",
                    Toast.LENGTH_SHORT
            ).show();

            finish();
            return;
        }

        // Lock the assigned exercise variation
        // for the duration of this session.

        recordExerciseId = exerciseId;

        if (FreestyleRecords.PUSHUPS
                .equals(exerciseId)) {

            try {

                recordExerciseId =
                        FreestyleRecords
                                .getAssignedPushupId(this);

                kneePushupMode =
                        FreestyleRecords.KNEE_PUSHUPS
                                .equals(recordExerciseId);

            } catch (RuntimeException exception) {

                Log.e(
                        TAG,
                        "Unable to load assigned push-up variation",
                        exception
                );

                Toast.makeText(
                        this,
                        "Unable to load workout plan",
                        Toast.LENGTH_SHORT
                ).show();

                finish();
                return;
            }
        }

        // Squats use portrait.
        // Push-ups and plank use landscape.

        if (FreestyleRecords.SQUATS
                .equals(exerciseId)) {

            setRequestedOrientation(
                    ActivityInfo
                            .SCREEN_ORIENTATION_PORTRAIT
            );

        } else {

            setRequestedOrientation(
                    ActivityInfo
                            .SCREEN_ORIENTATION_LANDSCAPE
            );
        }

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
                WindowManager.LayoutParams
                        .FLAG_KEEP_SCREEN_ON
        );

        setContentView(
                R.layout.activity_freestyle_camera
        );

        bindViews();

        configureExercise();

        endWorkoutButton.setOnClickListener(
                view -> endSession()
        );

        findViewById(
                R.id.freestyleReturnHomeButton
        ).setOnClickListener(
                view -> finish()
        );

        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        if (sessionEnded) {

                            finish();

                        } else {

                            endSession();
                        }
                    }
                }
        );

        voiceAssistant =
                new VoiceAssistant(this);

        voiceAssistant.initialize();

        cameraExecutor =
                Executors.newSingleThreadExecutor();

        if (checkWorkoutSecurity(true)) {
            return;
        }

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
    // ACCOUNT OWNERSHIP
    // =====================================

    private boolean isCurrentWorkoutUser() {

        return workoutUserUid != null

                && AccountDeletionState.isAccountActive(
                this,
                workoutUserUid
        );
    }

    private void abortAccountChangedWorkout() {

        sessionEnded = true;

        activityResumed = false;

        sessionHandler.removeCallbacksAndMessages(null);

        if (motionTimer != null) {
            motionTimer.reset();
        }

        if (workoutMetrics != null) {
            workoutMetrics.stopAllExercises();
        }

        endCalorieSession();

        finish();
    }

    // =====================================
    // SESSION CLOCK VALIDATION
    // =====================================

    private boolean hasSessionClockManipulation() {

        if (!sessionClockInitialized) {
            return true;
        }

        long currentElapsed =
                SystemClock.elapsedRealtime();

        if (currentElapsed <
                sessionStartElapsedTime) {

            return true;
        }

        long elapsedDuration =
                currentElapsed
                        - sessionStartElapsedTime;

        long expectedWallTime =
                sessionStartWallTime
                        + elapsedDuration;

        long clockDifference =
                System.currentTimeMillis()
                        - expectedWallTime;

        return clockDifference >
                TimeSecurityManager.MAX_CLOCK_DIFFERENCE

                || clockDifference <
                -TimeSecurityManager.MAX_CLOCK_DIFFERENCE;
    }

    // =====================================
    // PERSISTENT AND SESSION SECURITY
    // =====================================

    private boolean validateSessionSecurity(
            boolean forcePersistentCheck) {

        if (sessionSecurityFailed) {
            return false;
        }

        if (!isCurrentWorkoutUser()) {

            sessionSecurityFailed = true;

            securityFailureReason =
                    "Your workout account is unavailable.";

            return false;
        }

        if (hasSessionClockManipulation()) {

            sessionSecurityFailed = true;

            securityFailureReason =
                    "A device time change was detected. "
                            + "Restore the correct time "
                            + "and start a new workout.";

            return false;
        }

        long now =
                SystemClock.elapsedRealtime();

        boolean needsPersistentCheck =

                forcePersistentCheck

                        || lastPersistentCheck < 0L

                        || now < lastPersistentCheck

                        || now - lastPersistentCheck
                        >= SECURITY_CHECK_INTERVAL_MS;

        if (needsPersistentCheck) {

            TimeSecurityManager.Status status =
                    TimeSecurityManager.validateTime(this);

            lastPersistentCheck = now;

            if (status !=
                    TimeSecurityManager.Status.VALID) {

                sessionSecurityFailed = true;

                securityFailureReason =
                        TimeSecurityManager
                                .getStatusMessage(status);

                return false;
            }
        }

        if (!isCurrentWorkoutUser()) {

            sessionSecurityFailed = true;

            securityFailureReason =
                    "Your workout account has changed.";

            return false;
        }

        return true;
    }

    // =====================================
    // END INVALID WORKOUT
    // =====================================

    private boolean checkWorkoutSecurity(
            boolean forcePersistentCheck) {

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return true;
        }

        if (sessionEnded) {
            return true;
        }

        if (!validateSessionSecurity(
                forcePersistentCheck
        )) {

            Log.w(
                    TAG,
                    "Freestyle session restricted: "
                            + securityFailureReason
            );

            endSession();

            return true;
        }

        return false;
    }

    // =====================================
    // EXERCISE VALIDATION
    // =====================================

    private boolean isSupportedExercise(
            String id) {

        return FreestyleRecords.SQUATS.equals(id)

                || FreestyleRecords.PUSHUPS.equals(id)

                || FreestyleRecords.PLANK.equals(id);
    }

    // =====================================
    // VOICE GUIDANCE
    // =====================================

    private void speak(String message) {

        if (voiceAssistant != null) {

            voiceAssistant.speak(message);
        }
    }

    private void announceBegin() {

        if (beginSpoken || sessionEnded) {
            return;
        }

        beginSpoken = true;

        speak("Begin.");
    }

    private void announceRep(int reps) {

        if (!sessionEnded && reps > 0) {

            speak(String.valueOf(reps));
        }
    }

    // =====================================
    // CALORIE SESSION COORDINATION
    // =====================================

    private void beginCalorieSession() {

        if (!sessionEnded &&
                calorieSessionId == 0L) {

            calorieSessionId =
                    ActivityCaloriesManager
                            .beginCameraSession();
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
    // BIND VIEWS
    // =====================================

    private void bindViews() {

        skeletonOverlay =
                findViewById(
                        R.id.freestyleSkeletonOverlay
                );

        bodyStatus =
                findViewById(
                        R.id.freestyleBodyStatus
                );

        counter =
                findViewById(
                        R.id.freestyleCounter
                );

        sessionTitle =
                findViewById(
                        R.id.freestyleSessionTitle
                );

        endWorkoutButton =
                findViewById(
                        R.id.endFreestyleButton
                );

        summaryPanel =
                findViewById(
                        R.id.freestyleSummaryPanel
                );

        summaryExercise =
                findViewById(
                        R.id.freestyleSummaryExercise
                );

        summaryResult =
                findViewById(
                        R.id.freestyleSummaryResult
                );

        recordMessage =
                findViewById(
                        R.id.freestyleRecordMessage
                );

        summaryPanel.setVisibility(View.GONE);
    }

    // =====================================
    // CONFIGURE EXERCISE
    // =====================================

    private void configureExercise() {

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        beginSpoken = false;

        if (FreestyleRecords.SQUATS
                .equals(exerciseId)) {

            squatDetector.setUnlimitedMode(true);

            squatDetector.reset();

            skeletonOverlay.setLeftSideOnly(false);

            skeletonOverlay.setPlankMode(false);

            sessionTitle.setText(
                    "Freestyle · Squats"
            );

            counter.setText("Squats: 0");

            bodyStatus.setText(
                    "Stand upright to begin"
            );

        } else if (
                FreestyleRecords.PUSHUPS
                        .equals(exerciseId)) {

            // Use the push-up variation assigned
            // to the current Daily Quest.

            pushUpDetector = kneePushupMode

                    ? new KneePushUpDetector()

                    : new PushUpDetector();

            pushUpDetector.setUnlimitedMode(true);

            pushUpDetector.reset();

            skeletonOverlay.setLeftSideOnly(true);

            skeletonOverlay.setPlankMode(false);

            String exerciseName =
                    FreestyleRecords.getExerciseName(
                            recordExerciseId
                    );

            sessionTitle.setText(
                    "Freestyle · " + exerciseName
            );

            counter.setText(
                    exerciseName + ": 0"
            );

            bodyStatus.setText(

                    kneePushupMode

                            ? "Get into knee push-up position"

                            : "Get into push-up position"
            );

        } else {

            plankDetector.setUnlimitedMode(true);

            plankDetector.reset();

            skeletonOverlay.setLeftSideOnly(true);

            skeletonOverlay.setPlankMode(true);

            sessionTitle.setText(
                    "Freestyle · Plank"
            );

            counter.setText("Plank: 0 sec");

            bodyStatus.setText(
                    "Get into plank position"
            );
        }

        updateOverlayRotation();
    }

    // =====================================
    // INITIALIZE CAMERA
    // =====================================

    private void initializeCamera() {

        if (sessionEnded || posemarker != null) {
            return;
        }

        if (checkWorkoutSecurity(true)) {
            return;
        }

        try {

            setupPoseLandmarker();

            startCamera();

        } catch (Exception exception) {

            Log.e(
                    TAG,
                    "Freestyle camera initialization failed",
                    exception
            );

            Toast.makeText(
                    this,
                    "Unable to initialize camera",
                    Toast.LENGTH_LONG
            ).show();

            finish();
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
                PoseLandmarker.PoseLandmarkerOptions
                        .builder()

                        .setBaseOptions(baseOptions)

                        .setRunningMode(
                                RunningMode.LIVE_STREAM
                        )

                        .setResultListener((result, image) -> {

                            if (sessionEnded ||
                                    !activityResumed) {

                                return;
                            }

                            long timestamp =
                                    result.timestampMs();

                            if (timestamp <
                                    acceptFramesAfter) {

                                return;
                            }

                            List<NormalizedLandmark> landmarks =
                                    result.landmarks().isEmpty()

                                            ? null

                                            : result.landmarks()
                                              .get(0);

                            runOnUiThread(() ->

                                    handlePoseResult(
                                            landmarks,
                                            timestamp
                                    )
                            );
                        })

                        .setErrorListener(error -> {

                            Log.e(
                                    TAG,
                                    "Freestyle MediaPipe error",
                                    error
                            );
                        })

                        .build();

        posemarker =
                PoseLandmarker.createFromOptions(
                        this,
                        options
                );
    }

    private void rejectPreviousFrames() {

        acceptFramesAfter =
                SystemClock.elapsedRealtimeNanos()
                        / 1_000_000L;
    }

    private void handlePoseResult(
            List<NormalizedLandmark> landmarks,
            long timestamp) {

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (sessionEnded || !activityResumed) {
            return;
        }

        if (timestamp < acceptFramesAfter

                || timestamp <= lastProcessedTimestamp) {

            return;
        }

        lastProcessedTimestamp = timestamp;

        // Session clock checks are lightweight.
        // Persistent checks are rate-limited.

        if (checkWorkoutSecurity(false)) {
            return;
        }

        if (landmarks == null ||
                landmarks.isEmpty()) {

            onPoseLost();

        } else {

            processPose(landmarks);
        }
    }

    // =====================================
    // CAMERA X
    // =====================================

    private void startCamera() {

        PreviewView previewView =
                findViewById(
                        R.id.freestyleCameraView
                );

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

        previewView.post(
                this::updateCameraRotation
        );

        analysis.setAnalyzer(
                cameraExecutor,
                image -> {

                    try {

                        if (sessionEnded

                                || !activityResumed

                                || posemarker == null) {

                            return;
                        }

                        long timestamp =
                                SystemClock.elapsedRealtimeNanos()
                                        / 1_000_000L;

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

                        posemarker.detectAsync(
                                mpImage,
                                processing,
                                timestamp
                        );

                    } catch (Exception exception) {

                        if (!sessionEnded) {

                            Log.e(
                                    TAG,
                                    "Freestyle frame processing failed",
                                    exception
                            );
                        }

                    } finally {

                        image.close();
                    }
                }
        );

        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);

        future.addListener(() -> {

            try {

                if (sessionEnded

                        || isFinishing()

                        || isDestroyed()) {

                    return;
                }

                if (checkWorkoutSecurity(true)) {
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

                Log.i(
                        TAG,
                        "FREESTYLE_CAMERA_STARTED mode="
                                + recordExerciseId
                );

            } catch (Exception exception) {

                Log.e(
                        TAG,
                        "Unable to bind Freestyle camera",
                        exception
                );

                Toast.makeText(
                        this,
                        "Unable to open camera",
                        Toast.LENGTH_SHORT
                ).show();

                finish();
            }

        }, ContextCompat.getMainExecutor(this));
    }

    // =====================================
    // CAMERA ROTATION
    // =====================================

    private void updateCameraRotation() {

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

        updateOverlayRotation();
    }

    private void updateOverlayRotation() {

        if (skeletonOverlay == null) {
            return;
        }

        int rotation =
                getWindowManager()
                        .getDefaultDisplay()
                        .getRotation();

        skeletonOverlay.setDisplayRotation(
                rotation
        );
    }

    private boolean isCorrectWorkoutOrientation() {

        int orientation =
                getResources()
                        .getConfiguration()
                        .orientation;

        if (FreestyleRecords.SQUATS
                .equals(exerciseId)) {

            return orientation ==
                    Configuration.ORIENTATION_PORTRAIT;
        }

        return orientation ==
                Configuration.ORIENTATION_LANDSCAPE;
    }

    @Override
    public void onConfigurationChanged(
            Configuration newConfig) {

        super.onConfigurationChanged(newConfig);

        rejectPreviousFrames();

        if (sessionEnded) {

            if (summaryPanel != null

                    && newConfig.orientation ==
                    Configuration.ORIENTATION_PORTRAIT) {

                summaryPanel.post(
                        this::showSummaryWhenPortrait
                );
            }

            return;
        }

        if (motionTimer == null ||
                workoutMetrics == null) {

            return;
        }

        if (checkWorkoutSecurity(true)) {
            return;
        }

        motionTimer.reset();

        workoutMetrics.stopAllExercises();

        if (FreestyleRecords.PLANK
                .equals(exerciseId)) {

            pausePlankTracking();

        } else if (
                FreestyleRecords.PUSHUPS
                        .equals(exerciseId)) {

            pushUpDetector.pauseForOrientation();

        } else if (
                FreestyleRecords.SQUATS
                        .equals(exerciseId)) {

            squatDetector.onTrackingLost();

            squatReadySince = 0L;
        }

        if (skeletonOverlay != null) {

            skeletonOverlay.setLandmarks(null);

            skeletonOverlay.post(
                    this::updateCameraRotation
            );
        }
    }

    // =====================================
    // PROCESS POSE
    // =====================================

    private void processPose(
            List<NormalizedLandmark> landmarks) {

        if (sessionEnded || !activityResumed) {
            return;
        }

        if (!isCorrectWorkoutOrientation()) {

            motionTimer.reset();

            if (FreestyleRecords.PLANK
                    .equals(exerciseId)) {

                pausePlankTracking();
            }

            return;
        }

        if (FreestyleRecords.SQUATS
                .equals(exerciseId)) {

            processSquat(landmarks);

        } else if (
                FreestyleRecords.PUSHUPS
                        .equals(exerciseId)) {

            processPushUp(landmarks);

        } else {

            processPlank(landmarks);
        }
    }

    // =====================================
    // SQUAT DETECTION
    // =====================================

    private void processSquat(
            List<NormalizedLandmark> landmarks) {

        long now =
                SystemClock.elapsedRealtime();

        if (!areSquatLandmarksVisible(
                landmarks
        )) {

            onSquatTrackingMissing();

            return;
        }

        squatMissingSince = 0L;

        squatLossConfirmed = false;

        skeletonOverlay.setLandmarks(
                landmarks
        );

        ExerciseResult result =
                squatDetector.detect(landmarks);

        skeletonOverlay.setCorrectForm(
                result.correctForm
        );

        counter.setText(
                "Squats: " + result.count
        );

        // Initial readiness confirmation.

        if (!squatSessionReady) {

            if (squatDetector.isReady()) {

                if (squatReadySince == 0L) {

                    squatReadySince = now;
                }

                bodyStatus.setText(
                        "Body detected"
                );

                if (now - squatReadySince >=
                        SQUAT_READY_DELAY_MS) {

                    // Do not count repetitions before
                    // the readiness confirmation.

                    squatDetector.reset();

                    squatSessionReady = true;

                    squatReadySince = 0L;

                    counter.setText("Squats: 0");

                    bodyStatus.setText("Begin");

                    announceBegin();
                }

            } else {

                squatReadySince = 0L;

                bodyStatus.setText(
                        "Stand upright"
                );
            }

            return;
        }

        // Verified repetition.

        if (result.newRep) {

            if (!setStarted) {

                startSet(now);
            }

            noteActivity(now);

            bodyStatus.setText(
                    "Rep "
                            + result.count
                            + " counted"
            );

            announceRep(result.count);
        }

        boolean formValid =

                result.correctForm

                        || result.newRep;

        if (setStarted) {

            if (formValid) {

                noteJointMotion(
                        landmarks,
                        true,
                        now
                );
            }

            updateForm(
                    now,
                    formValid,
                    true
            );
        }

        motionTimer.update(

                FreestyleRecords.SQUATS,

                landmarks,

                now,

                squatSessionReady && formValid,

                result.newRep && squatSessionReady
        );
    }

    // =====================================
    // SQUAT LANDMARK VALIDATION
    // =====================================

    private boolean areSquatLandmarksVisible(
            List<NormalizedLandmark> landmarks) {

        if (landmarks == null ||
                landmarks.size() <= 28) {

            return false;
        }

        for (int index : SQUAT_LANDMARKS) {

            NormalizedLandmark point =
                    landmarks.get(index);

            if (!Float.isFinite(point.x()) ||

                    !Float.isFinite(point.y())) {

                return false;
            }

            if (point.x() < -0.05f

                    || point.x() > 1.05f

                    || point.y() < -0.05f

                    || point.y() > 1.05f) {

                return false;
            }
        }

        return true;
    }

    private void onSquatTrackingMissing() {

        motionTimer.reset();

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "No body detected"
        );

        long now =
                SystemClock.elapsedRealtime();

        if (setStarted) {

            updateForm(
                    now,
                    false,
                    false
            );
        }

        if (squatMissingSince == 0L) {

            squatMissingSince = now;
        }

        if (!squatLossConfirmed

                && now - squatMissingSince
                >= TRACKING_GRACE_MS) {

            squatLossConfirmed = true;

            if (!setStarted) {

                squatSessionReady = false;

                squatReadySince = 0L;
            }

            squatDetector.onTrackingLost();
        }
    }

    // =====================================
    // PUSH-UP DETECTION
    // =====================================

    private void processPushUp(
            List<NormalizedLandmark> landmarks) {

        long now =
                SystemClock.elapsedRealtime();

        skeletonOverlay.setLandmarks(
                landmarks
        );

        // The selected detector handles standard
        // or knee push-up validation.

        PushUpDetector.Result result =
                pushUpDetector.update(
                        landmarks,
                        now
                );

        skeletonOverlay.setCorrectForm(
                result.green
        );

        String exerciseName =
                FreestyleRecords.getExerciseName(
                        recordExerciseId
                );

        counter.setText(
                exerciseName + ": " + result.reps
        );

        if (result.becameReady) {

            bodyStatus.setText("Begin");

            announceBegin();
        }

        if (!setStarted

                && (

                result.newRep

                        || result.state ==
                        PushUpDetector.State.DESCENDING

                        || result.state ==
                        PushUpDetector.State.BOTTOM

        )) {

            startSet(now);
        }

        if (result.newRep) {

            noteActivity(now);

            bodyStatus.setText(

                    "Rep "
                            + result.reps
                            + " counted"
            );

            announceRep(result.reps);

        } else if (result.paused) {

            bodyStatus.setText(

                    kneePushupMode

                            ? "Keep your knees bent and body aligned"

                            : "Keep your legs straight"
            );

        } else if (!result.green && !setStarted) {

            bodyStatus.setText(

                    kneePushupMode

                            ? "Get into knee push-up position"

                            : "Get into push-up position"
            );
        }

        boolean goodForm =

                landmarks != null

                        && (result.green || result.newRep)

                        && !result.paused;

        if (setStarted) {

            if (result.green && !result.paused) {

                noteJointMotion(
                        landmarks,
                        false,
                        now
                );
            }

            updateForm(

                    now,

                    result.green && !result.paused,

                    landmarks != null
            );
        }

        // Both push-up variations use the same
        // calorie estimation category.

        motionTimer.update(

                FreestyleRecords.PUSHUPS,

                landmarks,

                now,

                setStarted && goodForm,

                result.newRep
        );
    }

    // =====================================
    // PLANK DETECTION
    // =====================================

    private void processPlank(
            List<NormalizedLandmark> landmarks) {

        long now =
                SystemClock.elapsedRealtime();

        skeletonOverlay.setLandmarks(
                landmarks
        );

        PlankDetector.Result result =
                plankDetector.update(
                        landmarks,
                        now
                );

        latestPlankSeconds =
                result.elapsedSeconds;

        skeletonOverlay.setCorrectForm(
                result.goodForm
        );

        workoutMetrics.recordPlankSeconds(
                latestPlankSeconds
        );

        counter.setText(

                "Plank: "
                        + latestPlankSeconds
                        + " sec"
        );

        if (result.startedNow

                || result.running

                || result.elapsedSeconds > 0) {

            if (!setStarted) {

                startSet(now);

                announceBegin();
            }
        }

        if (!result.bodyVisible) {

            bodyStatus.setText(
                    "No body detected"
            );

        } else if (result.running) {

            bodyStatus.setText("Hold");

        } else if (!result.goodForm) {

            bodyStatus.setText(
                    "Adjust plank posture"
            );

        } else {

            bodyStatus.setText(
                    "Hold position"
            );
        }

        if (setStarted) {

            updateForm(

                    now,

                    result.goodForm && result.running,

                    result.bodyVisible
            );
        }
    }

    private void pausePlankTracking() {

        if (!FreestyleRecords.PLANK
                .equals(exerciseId)) {

            return;
        }

        PlankDetector.Result result =
                plankDetector.update(

                        null,

                        SystemClock.elapsedRealtime()
                );

        latestPlankSeconds =
                result.elapsedSeconds;

        workoutMetrics.recordPlankSeconds(
                latestPlankSeconds
        );
    }

    // =====================================
    // TRACKING LOSS
    // =====================================

    private void onPoseLost() {

        if (sessionEnded || !activityResumed) {

            return;
        }

        motionTimer.reset();

        if (!isCorrectWorkoutOrientation()) {

            return;
        }

        if (FreestyleRecords.SQUATS
                .equals(exerciseId)) {

            onSquatTrackingMissing();

            return;
        }

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "No body detected"
        );

        long now =
                SystemClock.elapsedRealtime();

        if (setStarted) {

            updateForm(
                    now,
                    false,
                    false
            );
        }

        if (FreestyleRecords.PUSHUPS
                .equals(exerciseId)) {

            pushUpDetector.update(
                    null,
                    now
            );

        } else {

            pausePlankTracking();
        }
    }

    // =====================================
    // START CONTINUOUS SET
    // =====================================

    private void startSet(long now) {

        if (setStarted || sessionEnded) {

            return;
        }

        setStarted = true;

        lastMovementAt = now;

        lastPoseAt = now;

        badFormSince = 0L;

        motionWarningSpoken = false;

        Log.i(

                TAG,

                "FREESTYLE_SET_STARTED exercise="
                        + recordExerciseId
        );
    }

    private void noteActivity(long now) {

        lastMovementAt = now;

        motionWarningSpoken = false;
    }

    // =====================================
    // FORM MONITORING
    // =====================================

    private void updateForm(
            long now,
            boolean goodForm,
            boolean poseVisible) {

        if (!setStarted || sessionEnded) {

            return;
        }

        lastPoseAt = now;

        currentFormValid = goodForm;

        bodyTracked = poseVisible;

        if (goodForm) {

            if (badFormSince != 0L) {

                noteActivity(now);

                previousMotionAngle = Double.NaN;
            }

            badFormSince = 0L;

        } else {

            motionTimer.reset();

            if (badFormSince == 0L) {

                badFormSince = now;

                previousMotionAngle = Double.NaN;
            }
        }
    }

    // =====================================
    // JOINT MOVEMENT MONITORING
    // =====================================

    private void noteJointMotion(
            List<NormalizedLandmark> landmarks,
            boolean squat,
            long now) {

        if (!setStarted || landmarks == null) {

            return;
        }

        int a = squat ? 23 : 11;

        int b = squat ? 25 : 13;

        int c = squat ? 27 : 15;

        if (landmarks.size() <= c) {

            return;
        }

        double angle =
                jointAngle(

                        landmarks.get(a),

                        landmarks.get(b),

                        landmarks.get(c)
                );

        if (!Double.isFinite(angle)) {

            return;
        }

        if (Double.isNaN(previousMotionAngle)) {

            previousMotionAngle = angle;

            lastMotionSampleAt = now;

            return;
        }

        if (Math.abs(
                angle - previousMotionAngle
        ) >= MOVEMENT_ANGLE_DEGREES

                && now - lastMotionSampleAt
                >= MIN_MOTION_SAMPLE_MS) {

            previousMotionAngle = angle;

            lastMotionSampleAt = now;

            noteActivity(now);
        }
    }

    private double jointAngle(
            NormalizedLandmark a,
            NormalizedLandmark b,
            NormalizedLandmark c) {

        double ux = a.x() - b.x();

        double uy = a.y() - b.y();

        double vx = c.x() - b.x();

        double vy = c.y() - b.y();

        double length =

                Math.hypot(ux, uy)

                        * Math.hypot(vx, vy);

        if (!Double.isFinite(length)

                || length < 0.00001) {

            return Double.NaN;
        }

        double cosine =
                (ux * vx + uy * vy)
                        / length;

        cosine = Math.max(

                -1.0,

                Math.min(1.0, cosine)
        );

        return Math.toDegrees(

                Math.acos(cosine)
        );
    }

    // =====================================
    // FREESTYLE INACTIVITY TIMER
    // =====================================

    private void checkSetTimeout(long now) {

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (!setStarted || sessionEnded) {

            return;
        }

        // Prevent stalled camera frames from
        // keeping a workout active indefinitely.

        if (lastPoseAt > 0L

                && now - lastPoseAt >= STALE_POSE_MS

                && badFormSince == 0L) {

            badFormSince = lastPoseAt;

            currentFormValid = false;

            bodyTracked = false;

            motionTimer.reset();

            if (FreestyleRecords.PLANK
                    .equals(exerciseId)) {

                pausePlankTracking();
            }
        }

        // =====================================
        // INCORRECT POSTURE
        // =====================================

        if (badFormSince > 0L) {

            long badMs =
                    now - badFormSince;

            if (badMs >= SET_TIMEOUT_MS) {

                endSession();

                return;
            }

            long lastWarningAgo =
                    now - lastWarningSpokenAt;

            // Only speak after sustained bad form.
            // Missing tracking receives a visual warning.

            if (bodyTracked

                    && badMs >= BAD_FORM_WARNING_MS

                    && (

                    lastWarningSpokenAt == 0L

                            || lastWarningAgo
                            >= WARNING_COOLDOWN_MS

            )) {

                lastWarningSpokenAt = now;

                speak("Correct your posture.");
            }

            long remaining =
                    Math.max(

                            1L,

                            (SET_TIMEOUT_MS
                                    - badMs
                                    + 999L)
                                    / 1000L
                    );

            bodyStatus.setText(

                    (bodyTracked

                            ? "Correct your form"

                            : "Return to camera")

                            + " - "
                            + remaining
                            + "s left"
            );

            return;
        }

        // Plank does not require continuous motion.

        if (FreestyleRecords.PLANK
                .equals(exerciseId)) {

            return;
        }

        // =====================================
        // MOVEMENT INACTIVITY
        // =====================================

        long idleMs =
                now - lastMovementAt;

        if (idleMs >= SET_TIMEOUT_MS) {

            endSession();

            return;
        }

        if (idleMs >= 3000L) {

            if (!motionWarningSpoken) {

                speak("Keep going.");

                motionWarningSpoken = true;
            }

            long remaining =
                    Math.max(

                            1L,

                            (SET_TIMEOUT_MS
                                    - idleMs
                                    + 999L)
                                    / 1000L
                    );

            bodyStatus.setText(

                    "Keep going - "

                            + remaining

                            + "s left"
            );
        }
    }

    // =====================================
    // END SESSION
    // =====================================

    private void endSession() {

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (sessionEnded) {

            return;
        }

        // Always perform a fresh security check
        // before finalizing any workout.

        boolean validSession =
                validateSessionSecurity(true);

        sessionEnded = true;

        rejectPreviousFrames();

        sessionHandler.removeCallbacks(
                sessionTicker
        );

        motionTimer.reset();

        workoutMetrics.stopAllExercises();

        if (FreestyleRecords.PLANK
                .equals(exerciseId)) {

            workoutMetrics.recordPlankSeconds(
                    latestPlankSeconds
            );
        }

        // Retrieve the verified result.

        int result;

        if (FreestyleRecords.SQUATS
                .equals(exerciseId)) {

            result = squatDetector.getReps();

        } else if (
                FreestyleRecords.PUSHUPS
                        .equals(exerciseId)) {

            result = pushUpDetector.getReps();

        } else {

            result = latestPlankSeconds;
        }

        result = Math.max(0, result);

        // Stop camera and calorie tracking
        // before the storage operations.

        stopCameraProcessing();

        endCalorieSession();

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        // =====================================
        // SECURE WORKOUT METRICS
        // =====================================

        if (validSession

                && workoutMetrics
                .getTotalDurationMillis() > 0L

                && validateSessionSecurity(true)

                && isCurrentWorkoutUser()) {

            try {

                workoutMetrics.saveSession(

                        this,

                        WorkoutMetrics.MODE_FREESTYLE
                );

            } catch (RuntimeException exception) {

                Log.e(

                        TAG,

                        "Unable to save Freestyle metrics",

                        exception
                );
            }
        }

        // =====================================
        // SEPARATE PERSONAL BEST RECORDS
        // =====================================

        int previousBest = 0;

        int personalBest = 0;

        boolean newBest = false;

        boolean trophyEarned = false;

        boolean recordStorageFailed = false;

        try {

            previousBest =
                    FreestyleRecords.getBest(

                            this,

                            recordExerciseId,

                            workoutUserUid
                    );

            personalBest = previousBest;

            if (validSession

                    && validateSessionSecurity(true)

                    && isCurrentWorkoutUser()) {

                // Keep record storage and trophy
                // evaluation serialized against
                // other personal-best operations.

                synchronized (FreestyleRecords.class) {

                    if (validateSessionSecurity(true)

                            && isCurrentWorkoutUser()) {

                        previousBest =
                                FreestyleRecords.getBest(

                                        this,

                                        recordExerciseId,

                                        workoutUserUid
                                );

                        if (result > previousBest) {

                            newBest =
                                    FreestyleRecords.saveIfBest(

                                            this,

                                            recordExerciseId,

                                            result,

                                            workoutUserUid
                                    );

                            if (!newBest

                                    && validateSessionSecurity(
                                    true
                            )

                                    && isCurrentWorkoutUser()) {

                                recordStorageFailed = true;
                            }
                        }

                        personalBest =
                                FreestyleRecords.getBest(

                                        this,

                                        recordExerciseId,

                                        workoutUserUid
                                );

                        // =====================================
                        // SECURE FREESTYLE TROPHY
                        // =====================================

                        if (newBest

                                && previousBest > 0

                                && result > previousBest

                                && validateSessionSecurity(
                                true
                        )

                                && isCurrentWorkoutUser()) {

                            trophyEarned =
                                    TrophyManager
                                            .awardFreestyleTrophy(

                                                    this,

                                                    previousBest,

                                                    result,

                                                    true,

                                                    workoutUserUid
                                            );
                        }
                    }
                }
            }

        } catch (RuntimeException exception) {

            recordStorageFailed = true;

            Log.e(

                    TAG,

                    "Unable to save Freestyle result",

                    exception
            );
        }

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        // Synchronize only after releasing the
        // personal-best storage lock.

        if (trophyEarned

                && isCurrentWorkoutUser()) {

            try {

                FirebaseSyncManager
                        .requestSynchronization();

            } catch (RuntimeException exception) {

                Log.e(

                        TAG,

                        "Unable to request leaderboard synchronization",

                        exception
                );
            }
        }

        Log.i(

                TAG,

                "FREESTYLE_ENDED exercise="

                        + recordExerciseId

                        + " result="

                        + result

                        + " newBest="

                        + newBest

                        + " trophyEarned="

                        + trophyEarned

                        + " securityFailed="

                        + sessionSecurityFailed

                        + " durationMs="

                        + workoutMetrics
                        .getTotalDurationMillis()

                        + " estimatedCalories="

                        + workoutMetrics
                        .getFormattedCalories()
        );

        // Announce completion after the last count.

        if (voiceAssistant != null) {

            if (sessionSecurityFailed) {

                voiceAssistant.speakAfterCurrent(
                        "Workout ended. Check your device time."
                );

            } else {

                voiceAssistant.speakAfterCurrent(
                        "Workout complete."
                );
            }
        }

        showWorkoutSummary(

                result,

                personalBest,

                newBest,

                trophyEarned,

                recordStorageFailed
        );
    }

    // =====================================
    // STOP CAMERA PROCESSING
    // =====================================

    private void stopCameraProcessing() {

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        if (cameraProvider != null) {

            cameraProvider.unbindAll();
        }

        if (skeletonOverlay != null) {

            skeletonOverlay.setLandmarks(null);

            skeletonOverlay.setCorrectForm(false);

            skeletonOverlay.setVisibility(
                    View.GONE
            );
        }

        if (bodyStatus != null) {

            bodyStatus.setVisibility(
                    View.GONE
            );
        }

        if (counter != null) {

            counter.setVisibility(
                    View.GONE
            );
        }

        if (sessionTitle != null) {

            sessionTitle.setVisibility(
                    View.GONE
            );
        }

        if (endWorkoutButton != null) {

            endWorkoutButton.setVisibility(
                    View.GONE
            );
        }
    }

    // =====================================
    // WORKOUT SUMMARY
    // =====================================

    private void showWorkoutSummary(
            int result,
            int personalBest,
            boolean newBest,
            boolean trophyEarned,
            boolean recordStorageFailed) {

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        String exerciseName =
                FreestyleRecords.getExerciseName(
                        recordExerciseId
                );

        String unit =
                FreestyleRecords.PLANK.equals(
                        exerciseId
                )

                        ? "sec"

                        : "reps";

        summaryExercise.setText(
                exerciseName
        );

        summaryResult.setText(

                result

                        + " "

                        + unit
        );

        // =====================================
        // SECURITY RESTRICTION SUMMARY
        // =====================================

        if (sessionSecurityFailed) {

            String message;

            if (trophyEarned) {

                message =
                        "Trophy earned before the time restriction.";

            } else if (newBest) {

                message =
                        "Personal best saved. "
                                + "No new trophy awarded.";

            } else {

                message =
                        "Session restricted. "
                                + "No new record or trophy saved.";
            }

            recordMessage.setText(

                    message

                            + "\n\n"

                            + securityFailureReason
            );

        } else if (recordStorageFailed) {

            recordMessage.setText(

                    "Unable to finish saving the result. "

                            + "Personal Best: "

                            + personalBest

                            + " "

                            + unit
            );

        } else if (trophyEarned) {

            recordMessage.setText(
                    "New Best! +1 Trophy"
            );

        } else if (newBest) {

            recordMessage.setText(
                    "New Personal Best!"
            );

        } else {

            recordMessage.setText(

                    "Personal Best: "

                            + personalBest

                            + " "

                            + unit
            );
        }

        updateSummaryWorkoutMetrics();

        setRequestedOrientation(

                ActivityInfo
                        .SCREEN_ORIENTATION_PORTRAIT
        );

        summaryPanel.post(
                this::showSummaryWhenPortrait
        );
    }

    private void updateSummaryWorkoutMetrics() {

        setOptionalSummaryText(

                "freestyleSummaryDuration",

                WorkoutMetrics.formatDuration(

                        workoutMetrics
                                .getTotalDurationMillis()
                )
        );

        setOptionalSummaryText(

                "freestyleSummaryCalories",

                workoutMetrics
                        .getFormattedCalories()
        );
    }

    private void setOptionalSummaryText(
            String idName,
            String value) {

        int viewId =
                getResources().getIdentifier(

                        idName,

                        "id",

                        getPackageName()
                );

        if (viewId == 0) {

            return;
        }

        TextView textView =
                findViewById(viewId);

        if (textView != null) {

            textView.setText(value);
        }
    }

    private void showSummaryWhenPortrait() {

        if (!sessionEnded

                || summaryShown

                || summaryPanel == null

                || isDestroyed()

                || isFinishing()) {

            return;
        }

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (getResources()
                .getConfiguration()
                .orientation

                != Configuration.ORIENTATION_PORTRAIT) {

            return;
        }

        summaryShown = true;

        summaryPanel.setAlpha(0f);

        summaryPanel.setScaleX(0.94f);

        summaryPanel.setScaleY(0.94f);

        summaryPanel.setVisibility(
                View.VISIBLE
        );

        summaryPanel.animate()

                .alpha(1f)

                .scaleX(1f)

                .scaleY(1f)

                .setDuration(300L)

                .start();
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

        if (isFinishing() || isDestroyed()) {

            return;
        }

        if (!isCurrentWorkoutUser()) {

            abortAccountChangedWorkout();

            return;
        }

        if (grantResults.length > 0

                && grantResults[0]
                == PackageManager.PERMISSION_GRANTED) {

            if (!checkWorkoutSecurity(true)) {

                initializeCamera();
            }

        } else {

            Toast.makeText(

                    this,

                    "Camera permission is required",

                    Toast.LENGTH_SHORT

            ).show();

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

        if (sessionEnded

                || !isSupportedExercise(exerciseId)

                || motionTimer == null) {

            return;
        }

        // Detect clock changes made while
        // Freestyle was in the background.

        if (checkWorkoutSecurity(true)) {

            return;
        }

        activityResumed = true;

        rejectPreviousFrames();

        beginCalorieSession();

        motionTimer.reset();

        long now =
                SystemClock.elapsedRealtime();

        if (setStarted) {

            lastMovementAt = now;

            lastPoseAt = now;

            badFormSince = 0L;

            previousMotionAngle = Double.NaN;

            currentFormValid = false;

            bodyTracked = false;

            motionWarningSpoken = false;
        }

        sessionHandler.removeCallbacks(
                sessionTicker
        );

        sessionHandler.post(
                sessionTicker
        );
    }

    // =====================================
    // ACTIVITY PAUSE
    // =====================================

    @Override
    protected void onPause() {

        activityResumed = false;

        rejectPreviousFrames();

        sessionHandler.removeCallbacks(
                sessionTicker
        );

        // Remember any detected restriction.
        // Do not reset the session clock anchor.

        if (!sessionEnded

                && sessionClockInitialized

                && isCurrentWorkoutUser()) {

            validateSessionSecurity(true);
        }

        if (motionTimer != null) {

            motionTimer.reset();
        }

        if (workoutMetrics != null) {

            workoutMetrics.stopAllExercises();
        }

        if (!sessionEnded

                && workoutMetrics != null

                && isCurrentWorkoutUser()) {

            if (FreestyleRecords.PLANK
                    .equals(exerciseId)) {

                pausePlankTracking();

            } else if (
                    FreestyleRecords.PUSHUPS
                            .equals(exerciseId)) {

                pushUpDetector.pauseForOrientation();

            } else if (
                    FreestyleRecords.SQUATS
                            .equals(exerciseId)) {

                squatDetector.onTrackingLost();

                squatReadySince = 0L;
            }
        }

        previousMotionAngle = Double.NaN;

        endCalorieSession();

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

        sessionEnded = true;

        activityResumed = false;

        if (motionTimer != null) {

            motionTimer.reset();
        }

        endCalorieSession();

        sessionHandler.removeCallbacksAndMessages(
                null
        );

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        if (cameraProvider != null) {

            cameraProvider.unbindAll();
        }

        // Close MediaPipe after pending
        // camera analyzer tasks finish.

        PoseLandmarker landmarkerToClose =
                posemarker;

        posemarker = null;

        if (cameraExecutor != null

                && !cameraExecutor.isShutdown()) {

            cameraExecutor.execute(() -> {

                if (landmarkerToClose != null) {

                    landmarkerToClose.close();
                }
            });

            cameraExecutor.shutdown();

        } else if (landmarkerToClose != null) {

            landmarkerToClose.close();
        }

        if (voiceAssistant != null) {

            voiceAssistant.shutdown();
        }

        super.onDestroy();
    }
}