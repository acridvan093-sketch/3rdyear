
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

public class FreestyleCameraActivity extends AppCompatActivity {

    private static final String TAG = "FitXFreestyle";

    public static final String EXTRA_EXERCISE =
            "fitx_freestyle_exercise";

    private static final int CAMERA_PERMISSION = 102;

    private static final long SQUAT_READY_DELAY_MS = 1500L;
    private static final long TRACKING_GRACE_MS = 700L;

    // Continuous-set settings.

    private static final long SET_TIMEOUT_MS = 6000L;
    private static final long BAD_FORM_WARNING_MS = 1500L;
    private static final long WARNING_COOLDOWN_MS = 4500L;
    private static final long STALE_POSE_MS = 1200L;
    private static final long TICK_INTERVAL_MS = 250L;

    // Filter small pose-tracking movements.

    private static final double MOVEMENT_ANGLE_DEGREES = 9.0;

    private static final long MIN_MOTION_SAMPLE_MS = 350L;

    // Avoid counting the full inactivity countdown
    // as active workout time.

    private static final long ACTIVE_MOTION_GRACE_MS = 2000L;

    private static final int[] SQUAT_LANDMARKS = {
            11, 12, 23, 24, 25, 26, 27, 28
    };

    // =====================================
    // WORKOUT METRICS
    // =====================================

    private final WorkoutMetrics workoutMetrics =
            new WorkoutMetrics();

    // =====================================
    // EXERCISE
    // =====================================

    private String exerciseId;

    private volatile boolean sessionEnded = false;
    private volatile boolean activityResumed = false;

    private int latestPlankSeconds = 0;

    // =====================================
    // DETECTORS
    // =====================================

    private final SquatDetector squatDetector =
            new SquatDetector();

    private final PushUpDetector pushUpDetector =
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

    // =====================================
    // UI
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
    // CONTINUOUS-SET MONITOR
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

    private final Runnable sessionTicker =
            new Runnable() {

                @Override
                public void run() {

                    if (sessionEnded || !activityResumed) {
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
    // INTENT HELPER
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
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        exerciseId = getIntent().getStringExtra(
                EXTRA_EXERCISE
        );

        if (!isSupportedExercise(exerciseId)) {

            Toast.makeText(
                    this,
                    "Invalid Freestyle exercise",
                    Toast.LENGTH_SHORT
            ).show();

            finish();
            return;
        }

        // Squats: portrait.
        // Push-ups and plank: landscape.

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            setRequestedOrientation(
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            );

        } else {

            setRequestedOrientation(
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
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
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

        setContentView(
                R.layout.activity_freestyle_camera
        );

        bindViews();

        configureExercise();

        // End Workout opens the summary directly.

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

        // Voice feedback.

        voiceAssistant = new VoiceAssistant(this);

        voiceAssistant.initialize();

        cameraExecutor =
                Executors.newSingleThreadExecutor();

        // Camera permission.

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

    private boolean isSupportedExercise(String id) {

        return FreestyleRecords.SQUATS.equals(id) ||
                FreestyleRecords.PUSHUPS.equals(id) ||
                FreestyleRecords.PLANK.equals(id);
    }

    // =====================================
    // BIND UI
    // =====================================

    private void bindViews() {

        skeletonOverlay = findViewById(
                R.id.freestyleSkeletonOverlay
        );

        bodyStatus = findViewById(
                R.id.freestyleBodyStatus
        );

        counter = findViewById(
                R.id.freestyleCounter
        );

        sessionTitle = findViewById(
                R.id.freestyleSessionTitle
        );

        endWorkoutButton = findViewById(
                R.id.endFreestyleButton
        );

        summaryPanel = findViewById(
                R.id.freestyleSummaryPanel
        );

        summaryExercise = findViewById(
                R.id.freestyleSummaryExercise
        );

        summaryResult = findViewById(
                R.id.freestyleSummaryResult
        );

        recordMessage = findViewById(
                R.id.freestyleRecordMessage
        );

        summaryPanel.setVisibility(View.GONE);
    }

    // =====================================
    // CONFIGURE SELECTED EXERCISE
    // =====================================

    private void configureExercise() {

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            squatDetector.setUnlimitedMode(true);

            squatDetector.reset();

            skeletonOverlay.setLeftSideOnly(false);

            skeletonOverlay.setPlankMode(false);

            sessionTitle.setText(
                    "Freestyle · Squats"
            );

            counter.setText(
                    "Squats: 0"
            );

            bodyStatus.setText(
                    "Stand upright to begin"
            );

        } else if (
                FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            pushUpDetector.setUnlimitedMode(true);

            pushUpDetector.reset();

            skeletonOverlay.setLeftSideOnly(true);

            skeletonOverlay.setPlankMode(false);

            sessionTitle.setText(
                    "Freestyle · Push-ups"
            );

            counter.setText(
                    "Push-ups: 0"
            );

            bodyStatus.setText(
                    "Get into push-up position"
            );

        } else {

            plankDetector.setUnlimitedMode(true);

            plankDetector.reset();

            skeletonOverlay.setLeftSideOnly(true);

            skeletonOverlay.setPlankMode(true);

            sessionTitle.setText(
                    "Freestyle · Plank"
            );

            counter.setText(
                    "Plank: 0 sec"
            );

            bodyStatus.setText(
                    "Get into plank position"
            );
        }

        updateOverlayRotation();
    }

    // =====================================
    // MEDIAPIPE INITIALIZATION
    // =====================================

    private void initializeCamera() {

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

                        .setResultListener(
                                (result, image) -> {

                                    if (sessionEnded ||
                                            !activityResumed) {

                                        return;
                                    }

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
                                }
                        )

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

    // =====================================
    // CAMERA SETUP
    // =====================================

    private void startCamera() {

        PreviewView previewView = findViewById(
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

        previewView.post(this::updateCameraRotation);

        analysis.setAnalyzer(
                cameraExecutor,
                image -> {

                    try {

                        if (sessionEnded ||
                                !activityResumed ||
                                posemarker == null) {

                            return;
                        }

                        Bitmap bitmap =
                                image.toBitmap();

                        MPImage mpImage =
                                new BitmapImageBuilder(
                                        bitmap
                                ).build();

                        ImageProcessingOptions processing =
                                ImageProcessingOptions
                                        .builder()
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

                        if (!sessionEnded) {

                            Log.e(
                                    TAG,
                                    "Freestyle frame processing failed",
                                    e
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

                if (sessionEnded ||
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

                Log.i(
                        TAG,
                        "FREESTYLE_CAMERA_STARTED mode="
                                + exerciseId
                );

            } catch (Exception e) {

                Log.e(
                        TAG,
                        "Unable to bind Freestyle camera",
                        e
                );
            }

        }, ContextCompat.getMainExecutor(this));
    }

    // =====================================
    // CAMERA AND OVERLAY ROTATION
    // =====================================

    private void updateCameraRotation() {

        int rotation = getWindowManager()
                .getDefaultDisplay()
                .getRotation();

        if (cameraPreview != null) {

            cameraPreview.setTargetRotation(rotation);
        }

        if (cameraAnalysis != null) {

            cameraAnalysis.setTargetRotation(rotation);
        }

        updateOverlayRotation();
    }

    private void updateOverlayRotation() {

        if (skeletonOverlay == null) {
            return;
        }

        int rotation = getWindowManager()
                .getDefaultDisplay()
                .getRotation();

        skeletonOverlay.setDisplayRotation(rotation);
    }

    private boolean isCorrectWorkoutOrientation() {

        int orientation =
                getResources()
                        .getConfiguration()
                        .orientation;

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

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

        // Show completion only after portrait
        // orientation has been restored.

        if (sessionEnded) {

            if (summaryPanel != null &&
                    newConfig.orientation ==
                            Configuration.ORIENTATION_PORTRAIT) {

                summaryPanel.post(
                        this::showSummaryWhenPortrait
                );
            }

            return;
        }

        workoutMetrics.stopExercise(exerciseId);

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

            workoutMetrics.stopExercise(exerciseId);

            return;
        }

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            processSquat(landmarks);

        } else if (
                FreestyleRecords.PUSHUPS.equals(exerciseId)) {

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

        long now = SystemClock.elapsedRealtime();

        if (!areSquatLandmarksVisible(landmarks)) {

            onSquatTrackingMissing();

            return;
        }

        squatMissingSince = 0L;

        squatLossConfirmed = false;

        skeletonOverlay.setLandmarks(landmarks);

        ExerciseResult result =
                squatDetector.detect(landmarks);

        skeletonOverlay.setCorrectForm(
                result.correctForm
        );

        counter.setText(
                "Squats: " + result.count
        );

        // WAIT FOR READINESS.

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

                    squatSessionReady = true;

                    bodyStatus.setText(
                            "Begin squats"
                    );

                    voiceAssistant.speak(
                            "Begin."
                    );
                }

            } else {

                squatReadySince = 0L;

                bodyStatus.setText(
                        "Stand upright"
                );
            }
        }

        // First valid repetition starts the set.

        if (result.newRep && squatSessionReady) {

            if (!setStarted) {

                startSet(now);
            }

            noteActivity(now);

            bodyStatus.setText(
                    "Rep " + result.count + " counted"
            );

            voiceAssistant.speak(
                    String.valueOf(result.count)
            );
        }

        if (setStarted) {

            boolean formValid =
                    result.correctForm || result.newRep;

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

        // =====================================
        // RECORD SQUAT WORKOUT TIME
        // =====================================

        boolean activeFrame =
                squatSessionReady &&
                        (result.correctForm || result.newRep);

        if (setStarted) {

            activeFrame = activeFrame &&
                    now - lastMovementAt
                            <= ACTIVE_MOTION_GRACE_MS;
        }

        workoutMetrics.recordFrame(
                FreestyleRecords.SQUATS,
                now,
                activeFrame
        );
    }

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

            if (point.x() < -0.05f ||
                    point.x() > 1.05f ||
                    point.y() < -0.05f ||
                    point.y() > 1.05f) {

                return false;
            }
        }

        return true;
    }

    private void onSquatTrackingMissing() {

        // Stop accumulating active squat time.

        workoutMetrics.stopExercise(
                FreestyleRecords.SQUATS
        );

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "No body detected"
        );

        long now = SystemClock.elapsedRealtime();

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

        if (!squatLossConfirmed &&
                now - squatMissingSince >=
                        TRACKING_GRACE_MS) {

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

        long now = SystemClock.elapsedRealtime();

        skeletonOverlay.setLandmarks(landmarks);

        PushUpDetector.Result result =
                pushUpDetector.update(
                        landmarks,
                        now
                );

        skeletonOverlay.setCorrectForm(
                result.green
        );

        counter.setText(
                "Push-ups: " + result.reps
        );

        if (result.becameReady) {

            bodyStatus.setText(
                    "Ready - Begin push-ups"
            );

            voiceAssistant.speak(
                    "Begin."
            );
        }

        // Start when actual movement begins.

        if (!setStarted &&
                (result.newRep ||
                        result.state ==
                                PushUpDetector.State.DESCENDING ||
                        result.state ==
                                PushUpDetector.State.BOTTOM)) {

            startSet(now);
        }

        if (result.newRep) {

            noteActivity(now);

            bodyStatus.setText(
                    "Rep " + result.reps + " counted"
            );

            voiceAssistant.speak(
                    String.valueOf(result.reps)
            );

        } else if (result.paused) {

            bodyStatus.setText(
                    "Adjust push-up position"
            );
        }

        if (setStarted) {

            boolean goodForm =
                    result.green && !result.paused;

            if (goodForm) {

                noteJointMotion(
                        landmarks,
                        false,
                        now
                );
            }

            updateForm(
                    now,
                    goodForm,
                    landmarks != null
            );
        }

        // =====================================
        // RECORD ACTIVE PUSH-UP TIME
        // =====================================

        workoutMetrics.recordFrame(
                FreestyleRecords.PUSHUPS,
                now,
                setStarted &&
                        landmarks != null &&
                        result.green &&
                        !result.paused &&
                        now - lastMovementAt
                                <= ACTIVE_MOTION_GRACE_MS
        );
    }

    // =====================================
    // PLANK DETECTION
    // =====================================

    private void processPlank(
            List<NormalizedLandmark> landmarks) {

        long now = SystemClock.elapsedRealtime();

        skeletonOverlay.setLandmarks(landmarks);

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

        // =====================================
        // RECORD VERIFIED PLANK TIME
        // =====================================

        workoutMetrics.recordPlankSeconds(
                latestPlankSeconds
        );

        counter.setText(
                "Plank: "
                        + latestPlankSeconds
                        + " sec"
        );

        if (result.startedNow ||
                result.running ||
                result.elapsedSeconds > 0) {

            if (!setStarted) {

                startSet(now);

                voiceAssistant.speak(
                        "Begin."
                );
            }
        }

        if (!result.bodyVisible) {

            bodyStatus.setText(
                    "No body detected"
            );

        } else if (result.running) {

            bodyStatus.setText(
                    "Hold"
            );

        } else if (!result.goodForm) {

            bodyStatus.setText(
                    "Adjust plank posture"
            );

        } else {

            bodyStatus.setText(
                    "Hold position"
            );
        }

        // Stillness is valid during plank.

        if (setStarted) {

            updateForm(
                    now,
                    result.goodForm && result.running,
                    result.bodyVisible
            );
        }
    }

    // =====================================
    // TRACKING LOSS
    // =====================================

    private void onPoseLost() {

        if (sessionEnded || !activityResumed) {

            return;
        }

        workoutMetrics.stopExercise(exerciseId);

        if (!isCorrectWorkoutOrientation()) {

            return;
        }

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            onSquatTrackingMissing();

            return;
        }

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "No body detected"
        );

        long now = SystemClock.elapsedRealtime();

        if (setStarted) {

            updateForm(
                    now,
                    false,
                    false
            );
        }

        if (FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            pushUpDetector.update(
                    null,
                    now
            );

        } else {

            PlankDetector.Result result =
                    plankDetector.update(
                            null,
                            now
                    );

            latestPlankSeconds =
                    result.elapsedSeconds;

            workoutMetrics.recordPlankSeconds(
                    latestPlankSeconds
            );
        }
    }

    // =====================================
    // CONTINUOUS-SET CONTROL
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
                        + exerciseId
        );
    }

    private void noteActivity(long now) {

        lastMovementAt = now;

        motionWarningSpoken = false;
    }

    // =====================================
    // FORM TRACKING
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

                // Recovery resets inactivity clock.

                noteActivity(now);

                previousMotionAngle = Double.NaN;
            }

            badFormSince = 0L;

        } else {

            workoutMetrics.stopExercise(exerciseId);

            if (badFormSince == 0L) {

                badFormSince = now;

                previousMotionAngle = Double.NaN;
            }
        }
    }

    // =====================================
    // MOVEMENT TRACKING
    // =====================================

    private void noteJointMotion(
            List<NormalizedLandmark> landmarks,
            boolean squat,
            long now) {

        if (!setStarted || landmarks == null) {

            return;
        }

        // Squat: hip-knee-ankle.
        // Push-up: shoulder-elbow-wrist.

        int a = squat ? 23 : 11;

        int b = squat ? 25 : 13;

        int c = squat ? 27 : 15;

        if (landmarks.size() <= c) {

            return;
        }

        double angle = jointAngle(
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

        if (Math.abs(angle - previousMotionAngle) >=
                MOVEMENT_ANGLE_DEGREES &&
                now - lastMotionSampleAt >=
                        MIN_MOTION_SAMPLE_MS) {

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
                Math.hypot(ux, uy) *
                        Math.hypot(vx, vy);

        if (length < 0.00001) {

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

    // =====================================
    // SIX-SECOND TIMEOUT
    // =====================================

    private void checkSetTimeout(long now) {

        if (!setStarted ||
                sessionEnded ||
                !activityResumed) {

            return;
        }

        // Detect stalled camera tracking.

        if (lastPoseAt > 0L &&
                now - lastPoseAt >= STALE_POSE_MS &&
                badFormSince == 0L) {

            badFormSince = lastPoseAt;

            currentFormValid = false;

            bodyTracked = false;

            workoutMetrics.stopExercise(exerciseId);

            if (FreestyleRecords.PLANK.equals(exerciseId)) {

                PlankDetector.Result result =
                        plankDetector.update(
                                null,
                                now
                        );

                latestPlankSeconds =
                        result.elapsedSeconds;

                workoutMetrics.recordPlankSeconds(
                        latestPlankSeconds
                );
            }
        }

        // =====================================
        // BAD-FORM TIMEOUT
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

            if (badMs >= BAD_FORM_WARNING_MS &&
                    (lastWarningSpokenAt == 0L ||
                            lastWarningAgo >=
                                    WARNING_COOLDOWN_MS)) {

                lastWarningSpokenAt = now;

                voiceAssistant.speak(
                        bodyTracked
                                ? "Adjust your posture."
                                : "Return to position."
                );
            }

            long remaining = Math.max(
                    1L,
                    (SET_TIMEOUT_MS - badMs + 999L)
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

        // Plank does not require movement.

        if (FreestyleRecords.PLANK.equals(exerciseId)) {

            return;
        }

        // =====================================
        // INACTIVITY TIMEOUT
        // =====================================

        long idleMs =
                now - lastMovementAt;

        // Stop calorie timing before the
        // complete inactivity timeout.

        if (idleMs >= ACTIVE_MOTION_GRACE_MS) {

            workoutMetrics.stopExercise(exerciseId);
        }

        if (idleMs >= SET_TIMEOUT_MS) {

            endSession();

            return;
        }

        if (idleMs >= 3000L) {

            if (!motionWarningSpoken) {

                voiceAssistant.speak(
                        "Keep moving."
                );

                motionWarningSpoken = true;
            }

            long remaining = Math.max(
                    1L,
                    (SET_TIMEOUT_MS - idleMs + 999L)
                            / 1000L
            );

            bodyStatus.setText(
                    "Keep moving - "
                            + remaining
                            + "s left"
            );
        }
    }

    // =====================================
    // END SESSION
    // =====================================

    private void endSession() {

        if (sessionEnded) {

            return;
        }

        sessionEnded = true;

        sessionHandler.removeCallbacks(
                sessionTicker
        );

        // Stop movement timers.

        workoutMetrics.stopExercise(
                FreestyleRecords.SQUATS
        );

        workoutMetrics.stopExercise(
                FreestyleRecords.PUSHUPS
        );

        // Save the final plank duration.

        if (FreestyleRecords.PLANK.equals(exerciseId)) {

            workoutMetrics.recordPlankSeconds(
                    latestPlankSeconds
            );
        }

        int result;

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            result = squatDetector.getReps();

        } else if (
                FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            result = pushUpDetector.getReps();

        } else {

            result = latestPlankSeconds;
        }

        // =====================================
        // SAVE FREESTYLE WORKOUT METRICS
        // =====================================

        if (result > 0 &&
                workoutMetrics.getTotalDurationMillis() > 0L) {

            workoutMetrics.saveSession(
                    this,
                    WorkoutMetrics.MODE_FREESTYLE
            );
        }

        // Preserve personal-best system.

        boolean newBest =
                FreestyleRecords.saveIfBest(
                        this,
                        exerciseId,
                        result
                );

        int personalBest =
                FreestyleRecords.getBest(
                        this,
                        exerciseId
                );

        stopCameraProcessing();

        Log.i(
                TAG,
                "FREESTYLE_ENDED exercise="
                        + exerciseId
                        + " result="
                        + result
                        + " newBest="
                        + newBest
                        + " durationMs="
                        + workoutMetrics.getTotalDurationMillis()
                        + " estimatedCalories="
                        + workoutMetrics.getFormattedCalories()
        );

        voiceAssistant.speak(
                "Workout complete."
        );

        showWorkoutSummary(
                result,
                personalBest,
                newBest
        );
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

        skeletonOverlay.setLandmarks(null);

        skeletonOverlay.setCorrectForm(false);

        skeletonOverlay.setVisibility(View.GONE);

        bodyStatus.setVisibility(View.GONE);

        counter.setVisibility(View.GONE);

        sessionTitle.setVisibility(View.GONE);

        endWorkoutButton.setVisibility(View.GONE);
    }

    // =====================================
    // WORKOUT SUMMARY
    // =====================================

    private void showWorkoutSummary(
            int result,
            int personalBest,
            boolean newBest) {

        String exerciseName;

        String unit;

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            exerciseName = "Squats";

            unit = "reps";

        } else if (
                FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            exerciseName = "Push-ups";

            unit = "reps";

        } else {

            exerciseName = "Plank";

            unit = "sec";
        }

        summaryExercise.setText(
                exerciseName
        );

        summaryResult.setText(
                result + " " + unit
        );

        if (newBest) {

            recordMessage.setText(
                    "🏆 New Personal Best!"
            );

        } else {

            recordMessage.setText(
                    "Personal Best: "
                            + personalBest
                            + " "
                            + unit
            );
        }

        // =====================================
        // UPDATE WORKOUT TIME AND CALORIES
        // =====================================

        updateSummaryWorkoutMetrics();

        // Return to portrait before
        // showing the completion card.

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        summaryPanel.post(
                this::showSummaryWhenPortrait
        );
    }

    // =====================================
    // SUMMARY METRICS
    // =====================================

    private void updateSummaryWorkoutMetrics() {

        // Display total active workout duration.

        setOptionalSummaryText(
                "freestyleSummaryDuration",

                WorkoutMetrics.formatDuration(
                        workoutMetrics.getTotalDurationMillis()
                )
        );

        // Display estimated active calories.

        setOptionalSummaryText(
                "freestyleSummaryCalories",

                workoutMetrics.getFormattedCalories()
        );
    }

    // =====================================
    // OPTIONAL SUMMARY TEXT HELPER
    // =====================================

    private void setOptionalSummaryText(
            String idName,
            String value) {

        int viewId =
                getResources().getIdentifier(
                        idName,
                        "id",
                        getPackageName()
                );

        // Avoid crashes until the new XML
        // metric TextViews have been added.

        if (viewId == 0) {

            return;
        }

        TextView textView =
                findViewById(viewId);

        if (textView != null) {

            textView.setText(value);
        }
    }

    // =====================================
    // PORTRAIT COMPLETION CARD
    // =====================================

    private void showSummaryWhenPortrait() {

        if (!sessionEnded ||
                summaryShown ||
                summaryPanel == null) {

            return;
        }

        if (getResources()
                .getConfiguration()
                .orientation !=
                Configuration.ORIENTATION_PORTRAIT) {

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

        if (requestCode == CAMERA_PERMISSION &&
                grantResults.length > 0 &&
                grantResults[0] ==
                        PackageManager.PERMISSION_GRANTED) {

            initializeCamera();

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

        activityResumed = true;

        if (sessionEnded || !isSupportedExercise(exerciseId)) {

            return;
        }

        // Restart timeout monitoring without
        // including time spent outside the app.

        long now = SystemClock.elapsedRealtime();

        if (setStarted) {

            lastMovementAt = now;

            lastPoseAt = now;

            badFormSince = 0L;

            previousMotionAngle = Double.NaN;

            currentFormValid = false;

            bodyTracked = false;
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

        sessionHandler.removeCallbacks(
                sessionTicker
        );

        workoutMetrics.stopExercise(
                FreestyleRecords.SQUATS
        );

        workoutMetrics.stopExercise(
                FreestyleRecords.PUSHUPS
        );

        // Pause plank tracking when the
        // workout screen is not active.

        if (!sessionEnded &&
                FreestyleRecords.PLANK.equals(exerciseId)) {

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

        previousMotionAngle = Double.NaN;

        super.onPause();
    }

    // =====================================
    // CLEANUP
    // =====================================

    @Override
    protected void onDestroy() {

        sessionEnded = true;

        activityResumed = false;

        sessionHandler.removeCallbacks(
                sessionTicker
        );

        if (cameraAnalysis != null) {

            cameraAnalysis.clearAnalyzer();
        }

        if (cameraProvider != null) {

            cameraProvider.unbindAll();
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
