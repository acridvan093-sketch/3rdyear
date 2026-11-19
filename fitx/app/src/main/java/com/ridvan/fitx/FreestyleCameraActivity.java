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
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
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

public class FreestyleCameraActivity
        extends AppCompatActivity {

    private static final String TAG =
            "FitXFreestyle";

    public static final String EXTRA_EXERCISE =
            "fitx_freestyle_exercise";

    private static final int CAMERA_PERMISSION = 102;

    private static final long SQUAT_READY_DELAY_MS =
            1500L;

    private static final long TRACKING_GRACE_MS =
            700L;

    private static final int[] SQUAT_LANDMARKS = {
            11, 12, 23, 24, 25, 26, 27, 28
    };

    // =====================================
    // SELECTED EXERCISE
    // =====================================

    private String exerciseId;
    private volatile boolean sessionEnded = false;

    private int latestPlankSeconds = 0;

    // =====================================
    // EXISTING DETECTORS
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

    // =====================================
    // SQUAT READINESS
    // =====================================

    private boolean squatSessionReady = false;
    private long squatReadySince = 0L;

    private long squatMissingSince = 0L;
    private boolean squatLossConfirmed = false;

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
                WindowManager.LayoutParams
                        .FLAG_KEEP_SCREEN_ON
        );

        setContentView(
                R.layout.activity_freestyle_camera
        );

        bindViews();
        configureExercise();

        endWorkoutButton.setOnClickListener(
                view -> confirmEndWorkout()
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
                            confirmEndWorkout();
                        }
                    }
                }
        );

        cameraExecutor =
                Executors.newSingleThreadExecutor();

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

            counter.setText("Squats: 0");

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

            counter.setText("Push-ups: 0");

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

            counter.setText("Plank: 0 sec");

            bodyStatus.setText(
                    "Get into plank position"
            );
        }

        updateOverlayRotation();
    }

    // =====================================
    // MEDIAPIPE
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

                                    if (sessionEnded) {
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

                if (sessionEnded || isFinishing()) {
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
                        "FREESTYLE_CAMERA_STARTED mode=" +
                                exerciseId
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

    @Override
    public void onConfigurationChanged(
            Configuration newConfig) {

        super.onConfigurationChanged(newConfig);

        if (skeletonOverlay != null) {

            skeletonOverlay.setLandmarks(null);
            skeletonOverlay.post(
                    this::updateCameraRotation
            );
        }
    }

    // =====================================
    // HANDLE POSE
    // =====================================

    private void processPose(
            List<NormalizedLandmark> landmarks) {

        if (sessionEnded) {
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
    // SQUATS
    // =====================================

    private void processSquat(
            List<NormalizedLandmark> landmarks) {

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

        if (!squatSessionReady) {

            if (squatDetector.isReady()) {

                if (squatReadySince == 0L) {

                    squatReadySince =
                            SystemClock.elapsedRealtime();
                }

                bodyStatus.setText("Body detected");

                if (SystemClock.elapsedRealtime()
                        - squatReadySince >=
                        SQUAT_READY_DELAY_MS) {

                    squatSessionReady = true;

                    bodyStatus.setText(
                            "Begin squats"
                    );
                }

            } else {

                squatReadySince = 0L;

                bodyStatus.setText(
                        "Stand upright"
                );
            }

        } else if (result.newRep) {

            bodyStatus.setText(
                    "Rep " + result.count + " counted"
            );
        }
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

        skeletonOverlay.setLandmarks(null);
        skeletonOverlay.setCorrectForm(false);

        bodyStatus.setText(
                "No body detected"
        );

        long now =
                SystemClock.elapsedRealtime();

        if (squatMissingSince == 0L) {

            squatMissingSince = now;
        }

        if (!squatLossConfirmed &&
                now - squatMissingSince >=
                        TRACKING_GRACE_MS) {

            squatLossConfirmed = true;

            squatSessionReady = false;
            squatReadySince = 0L;

            squatDetector.onTrackingLost();
        }
    }

    // =====================================
    // PUSH-UPS
    // =====================================

    private void processPushUp(
            List<NormalizedLandmark> landmarks) {

        skeletonOverlay.setLandmarks(landmarks);

        PushUpDetector.Result result =
                pushUpDetector.update(
                        landmarks,
                        SystemClock.elapsedRealtime()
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

        } else if (result.paused) {

            bodyStatus.setText(
                    "Adjust push-up position"
            );

        } else if (result.newRep) {

            bodyStatus.setText(
                    "Rep " + result.reps + " counted"
            );
        }
    }

    // =====================================
    // PLANK
    // =====================================

    private void processPlank(
            List<NormalizedLandmark> landmarks) {

        skeletonOverlay.setLandmarks(landmarks);

        PlankDetector.Result result =
                plankDetector.update(
                        landmarks,
                        SystemClock.elapsedRealtime()
                );

        latestPlankSeconds =
                result.elapsedSeconds;

        skeletonOverlay.setCorrectForm(
                result.goodForm
        );

        counter.setText(
                "Plank: " +
                        latestPlankSeconds +
                        " sec"
        );

        if (!result.bodyVisible) {

            bodyStatus.setText(
                    "No body detected"
            );

        } else if (result.startedNow ||
                result.running) {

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
    }

    // =====================================
    // TRACKING LOSS
    // =====================================

    private void onPoseLost() {

        if (sessionEnded) {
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

        if (FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            pushUpDetector.update(
                    null,
                    SystemClock.elapsedRealtime()
            );

        } else {

            PlankDetector.Result result =
                    plankDetector.update(
                            null,
                            SystemClock.elapsedRealtime()
                    );

            latestPlankSeconds =
                    result.elapsedSeconds;
        }
    }

    // =====================================
    // END WORKOUT CONFIRMATION
    // =====================================

    private void confirmEndWorkout() {

        if (sessionEnded) {
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("End Freestyle Workout?")
                .setMessage(
                        "Your verified personal best will " +
                                "be saved. What would you like to do?"
                )
                .setNegativeButton(
                        "Keep Going",
                        (dialog, which) -> dialog.dismiss()
                )
                .setNeutralButton(
                        "View Summary",
                        (dialog, which) -> endSession(true)
                )
                .setPositiveButton(
                        "End & Return Home",
                        (dialog, which) -> endSession(false)
                )
                .show();
    }

    // =====================================
    // STOP AND SAVE
    // =====================================

    private void endSession(boolean showSummary) {

        if (sessionEnded) {
            return;
        }

        sessionEnded = true;

        int result;

        if (FreestyleRecords.SQUATS.equals(exerciseId)) {

            result = squatDetector.getReps();

        } else if (
                FreestyleRecords.PUSHUPS.equals(exerciseId)) {

            result = pushUpDetector.getReps();

        } else {

            result = latestPlankSeconds;
        }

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
                "FREESTYLE_ENDED exercise=" +
                        exerciseId +
                        " result=" +
                        result +
                        " newBest=" +
                        newBest
        );

        if (!showSummary) {

            finish();
            return;
        }

        showWorkoutSummary(
                result,
                personalBest,
                newBest
        );
    }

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
    // FREESTYLE SUMMARY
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

        summaryExercise.setText(exerciseName);

        summaryResult.setText(
                result + " " + unit
        );

        if (newBest) {

            recordMessage.setText(
                    "🏆 New Personal Best!"
            );

        } else {

            recordMessage.setText(
                    "Personal Best: " +
                            personalBest +
                            " " +
                            unit
            );
        }

        // Match the Daily Quest behavior:
        // return to portrait for the summary.
        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        );

        summaryPanel.setAlpha(0f);
        summaryPanel.setVisibility(View.VISIBLE);

        summaryPanel.animate()
                .alpha(1f)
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
    // CLEANUP
    // =====================================

    @Override
    protected void onDestroy() {

        sessionEnded = true;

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
