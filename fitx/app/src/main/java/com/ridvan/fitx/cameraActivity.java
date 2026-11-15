
        package com.ridvan.fitx;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class cameraActivity extends AppCompatActivity {

    private PoseLandmarker posemarker;
    private TextView bodyStatus;
    private TextView repCounter;

    private ExecutorService cameraExecutor;
    private VoiceAssistant voiceAssistant;

    private boolean readySpoken = false;
    private long bodyDetectedTime = 0;

    // Squat variables
    private int repCount = 0;
    private boolean squatDown = false;
    private int squatDownFrames = 0;

    private double standingHipY = 0;
    private double bodyHeight = 0;
    private boolean standingPositionSaved = false;

    // Push-up variables
    private int pushUpCount = 0;
    private boolean pushUpDown = false;
    private int pushUpDownFrames = 0;

    private boolean pushUpPositionSaved = false;
    private double pushUpTopShoulderY = 0;

    // Used to make sure the user has stayed in the correct
// side-view standing position before we give the next instruction.
    private long pushUpSideDetectedTime = 0;
    private boolean pushUpInstructionGiven = false;
    private boolean pushUpPositionInstructionGiven = false;
    // Workout stages
    private static final int SQUAT_STAGE = 0;
    private static final int PUSH_UP_POSITIONING_STAGE = 1;
    private static final int PUSH_UP_STAGE = 2;

    private int workoutStage = SQUAT_STAGE;

    private static final int SQUAT_LIMIT = 10;

    // Stops squat detection after 10 reps
    private boolean squatFinished = false;


    private void setupPoseLandmarker() {

        BaseOptions baseOptions = BaseOptions.builder()
                .setModelAssetPath("pose_landmarker_lite.task")
                .build();

        PoseLandmarker.PoseLandmarkerOptions.Builder optionsBuilder =
                PoseLandmarker.PoseLandmarkerOptions.builder()
                        .setBaseOptions(baseOptions)
                        .setRunningMode(RunningMode.LIVE_STREAM);

        optionsBuilder
                .setResultListener((result, inputImage) -> {

                    if (!result.landmarks().isEmpty()) {

                        List<NormalizedLandmark> landmarks =
                                result.landmarks().get(0);

                        runOnUiThread(() ->
                                skeletonOverlay.setLandmarks(landmarks));

                        int[] requiredLandmarks = {
                                0, 11, 12, 13, 14, 15, 16,
                                23, 24, 25, 26, 27, 28
                        };

                        boolean bodyVisible = true;

                        for (int index : requiredLandmarks) {

                            NormalizedLandmark landmark = landmarks.get(index);

                            if (landmark.x() < 0.02f ||
                                    landmark.x() > 0.98f ||
                                    landmark.y() < 0.02f ||
                                    landmark.y() > 0.98f) {

                                bodyVisible = false;
                                break;
                            }
                        }

                        if (workoutStage == SQUAT_STAGE) {

                            if (bodyVisible) {

                                runOnUiThread(() ->
                                        bodyStatus.setText(R.string.body_detected));

                                if (!readySpoken) {

                                    if (bodyDetectedTime == 0) {
                                        bodyDetectedTime =
                                                System.currentTimeMillis();
                                    }

                                    long elapsedTime =
                                            System.currentTimeMillis()
                                                    - bodyDetectedTime;

                                    if (elapsedTime >= 2500) {

                                        readySpoken = true;

                                        voiceAssistant.speak("Ready");
                                    }
                                }

                                if (readySpoken) {

                                    if (workoutStage == SQUAT_STAGE &&
                                            !squatFinished) {

                                        detectSquat(landmarks);

                                    } else if (workoutStage ==
                                            PUSH_UP_POSITIONING_STAGE) {

                                        detectPushUpPositioning(landmarks);

                                    } else if (workoutStage ==
                                            PUSH_UP_STAGE) {

                                        detectPushUp(landmarks);
                                    }
                                }

                            } else {

                                bodyDetectedTime = 0;

                                runOnUiThread(() ->
                                        bodyStatus.setText(R.string.move_back));
                            }
                        }

                    } else {

                        // No pose detected: reset the readiness timer.
                        bodyDetectedTime = 0;

                        runOnUiThread(() ->
                                bodyStatus.setText(R.string.no_body_detected));
                    }
                })
                .setErrorListener(error -> {

                    runOnUiThread(() ->
                            bodyStatus.setText(
                                    R.string.MediaPiperror));

                    Log.e(
                            "MediaPipe",
                            "PoseLandmarker error",
                            error
                    );
                });

        PoseLandmarker.PoseLandmarkerOptions options =
                optionsBuilder.build();

        posemarker =
                PoseLandmarker.createFromOptions(this, options);
    }


    // Detect one squat
    private void detectSquat(List<NormalizedLandmark> landmarks) {

        if (squatFinished) {
            return;
        }

        NormalizedLandmark rightHip = landmarks.get(24);
        NormalizedLandmark rightKnee = landmarks.get(26);
        NormalizedLandmark rightAnkle = landmarks.get(28);

        NormalizedLandmark leftHip = landmarks.get(23);
        NormalizedLandmark leftKnee = landmarks.get(25);
        NormalizedLandmark leftAnkle = landmarks.get(27);

        NormalizedLandmark rightShoulder = landmarks.get(12);
        NormalizedLandmark leftShoulder = landmarks.get(11);

        double rightAngle = calculateAngle(
                rightHip,
                rightKnee,
                rightAnkle
        );

        double leftAngle = calculateAngle(
                leftHip,
                leftKnee,
                leftAnkle
        );

        double hipY = (rightHip.y() + leftHip.y()) / 2.0;

        double shoulderY =
                (rightShoulder.y() + leftShoulder.y()) / 2.0;

        double ankleY =
                (rightAnkle.y() + leftAnkle.y()) / 2.0;

        bodyHeight = Math.abs(ankleY - shoulderY);


        // Save standing position
        if (!standingPositionSaved &&
                rightAngle > 160 &&
                leftAngle > 160 &&
                bodyHeight > 0.3) {

            standingHipY = hipY;
            standingPositionSaved = true;
        }


        // Calculate hip movement
        double hipMovement = hipY - standingHipY;

// FORM CHECK

        boolean standingCorrect =
                rightAngle > 160 &&
                        leftAngle > 160 &&
                        bodyHeight > 0.3;

        boolean squatCorrect =
                rightAngle < 110 &&
                        leftAngle < 110 &&
                        hipMovement > bodyHeight * 0.15;

        boolean correctForm =
                standingCorrect || squatCorrect;

        skeletonOverlay.setCorrectForm(correctForm);

        // =========================
        // SQUAT DOWN
        // =========================

        if (rightAngle < 110 &&
                leftAngle < 110 &&
                hipMovement > bodyHeight * 0.15) {

            squatDownFrames++;

            if (squatDownFrames >= 5) {
                squatDown = true;
            }

        } else {
            squatDownFrames = 0;
        }


        // =========================
// STAND UP
// =========================

        if (rightAngle > 160 &&
                leftAngle > 160 &&
                squatDown) {

            repCount++;

            squatDown = false;
            squatDownFrames = 0;

            runOnUiThread(() ->
                    repCounter.setText(
                            getString(
                                    R.string.beginningcount,
                                    repCount
                            )
                    )
            );

            // =========================
            // SQUAT LIMIT
            // =========================

            if (repCount >= SQUAT_LIMIT) {

                squatFinished = true;

                workoutStage = PUSH_UP_POSITIONING_STAGE;

                readySpoken = false;
                bodyDetectedTime = 0;

                pushUpSideDetectedTime = 0;
                pushUpPositionInstructionGiven = false;

                skeletonOverlay.setCorrectForm(false);

                voiceAssistant.speak(
                        "10. Squats complete. Turn to your right side."
                );

            } else {

                voiceAssistant.speak(
                        String.valueOf(repCount)
                );
            }
        }
    }
    private void detectPushUpPositioning(
            List<NormalizedLandmark> landmarks) {

        NormalizedLandmark leftShoulder = landmarks.get(11);
        NormalizedLandmark leftHip = landmarks.get(23);
        NormalizedLandmark leftAnkle = landmarks.get(27);

        // Angle of the left side of the body
        double bodyAngle = calculateAngle(
                leftShoulder,
                leftHip,
                leftAnkle
        );

        // Difference between shoulder and ankle
        double bodyHeight = Math.abs(
                leftAnkle.y() - leftShoulder.y()
        );

        double bodyWidth = Math.abs(
                leftAnkle.x() - leftShoulder.x()
        );

        // User should be standing sideways
        boolean standingSideways =
                bodyAngle > 150 &&
                        bodyHeight > 0.30 &&
                        bodyHeight > bodyWidth * 1.5;

        if (standingSideways) {

            // Correct side-view standing position
            skeletonOverlay.setCorrectForm(true);

            if (pushUpSideDetectedTime == 0) {
                pushUpSideDetectedTime =
                        System.currentTimeMillis();
            }

            long elapsed =
                    System.currentTimeMillis()
                            - pushUpSideDetectedTime;

            // Stay in correct position for 2.5 seconds
            if (elapsed >= 2500 &&
                    !pushUpInstructionGiven) {

                pushUpInstructionGiven = true;

                // Standing position is no longer the target
                skeletonOverlay.setCorrectForm(false);

                voiceAssistant.speak(
                        "Good. Now get into push up position."
                );

                workoutStage = PUSH_UP_STAGE;

                pushUpSideDetectedTime = 0;

                pushUpPositionSaved = false;
                pushUpDown = false;
                pushUpDownFrames = 0;
                pushUpCount = 0;
            }

        } else {

            // Incorrect side position
            skeletonOverlay.setCorrectForm(false);

            // Reset the stability timer
            pushUpSideDetectedTime = 0;
        }
    }




    private void detectPushUp(List<NormalizedLandmark> landmarks) {

        // =========================
        // LEFT-SIDE LANDMARKS ONLY
        // =========================

        NormalizedLandmark leftShoulder = landmarks.get(11);
        NormalizedLandmark leftElbow = landmarks.get(13);
        NormalizedLandmark leftWrist = landmarks.get(15);

        NormalizedLandmark leftHip = landmarks.get(23);
        NormalizedLandmark leftKnee = landmarks.get(25);
        NormalizedLandmark leftAnkle = landmarks.get(27);


        // =========================
        // LEFT ELBOW ANGLE
        // =========================

        double elbowAngle = calculateAngle(
                leftShoulder,
                leftElbow,
                leftWrist
        );


        // =========================
        // PUSH-UP BODY ALIGNMENT
        // =========================

        double shoulderX = leftShoulder.x();
        double shoulderY = leftShoulder.y();

        double hipX = leftHip.x();
        double hipY = leftHip.y();

        double ankleX = leftAnkle.x();
        double ankleY = leftAnkle.y();

        // Shoulder -> hip -> ankle angle.
        // A reasonably straight body should have a large angle.
        double bodyAngle = calculateAngle(
                leftShoulder,
                leftHip,
                leftAnkle
        );

        // In a side-view push-up, the body should be mostly
        // horizontal rather than vertical.
        double bodyWidth =
                Math.abs(ankleX - shoulderX);

        double bodyHeight =
                Math.abs(ankleY - shoulderY);

        boolean bodyIsHorizontal =
                bodyWidth > 0.20 &&
                        bodyHeight < bodyWidth * 0.45;

        boolean bodyIsStraight =
                bodyAngle > 150;

        boolean legsExtended =
                Math.abs(leftKnee.y() - leftAnkle.y()) > 0.05;

        boolean pushUpBodyPosition =
                bodyIsHorizontal &&
                        bodyIsStraight &&
                        legsExtended;


        // =========================
        // PUSH-UP FORM FEEDBACK
        // =========================

        boolean armsCorrect =
                elbowAngle > 150 ||
                        elbowAngle < 100;

        boolean correctPushUpPosition =
                pushUpBodyPosition &&
                        armsCorrect;

        skeletonOverlay.setCorrectForm(
                correctPushUpPosition
        );


        // =========================
        // SAVE TOP POSITION
        // =========================

        if (!pushUpPositionSaved) {

            if (pushUpBodyPosition &&
                    elbowAngle > 150) {

                pushUpTopShoulderY =
                        leftShoulder.y();

                pushUpPositionSaved = true;

                pushUpDown = false;
                pushUpDownFrames = 0;

                return;
            }
        }


        // =========================
        // DOWN POSITION
        // =========================

        if (!pushUpDown) {

            double shoulderDown =
                    leftShoulder.y() -
                            pushUpTopShoulderY;

            boolean shouldersMovedDown =
                    shoulderDown > 0.04;

            boolean elbowsBent =
                    elbowAngle < 100;

            if (pushUpBodyPosition &&
                    shouldersMovedDown &&
                    elbowsBent) {

                pushUpDownFrames++;

                if (pushUpDownFrames >= 5) {

                    pushUpDown = true;
                    pushUpDownFrames = 0;
                }

            } else {

                pushUpDownFrames = 0;
            }
        }


        // =========================
        // UP POSITION
        // =========================

        if (pushUpDown) {

            double shoulderUp =
                    pushUpTopShoulderY -
                            leftShoulder.y();

            boolean shouldersMovedUp =
                    shoulderUp > 0.04;

            boolean elbowsStraight =
                    elbowAngle > 150;

            if (pushUpBodyPosition &&
                    shouldersMovedUp &&
                    elbowsStraight) {

                pushUpCount++;

                pushUpDown = false;
                pushUpDownFrames = 0;

                voiceAssistant.speak(
                        String.valueOf(pushUpCount)
                );

                runOnUiThread(() ->
                        repCounter.setText(
                                getString(
                                        R.string.beginningcount,
                                        pushUpCount
                                )
                        )
                );
            }
        }
    }

    // Calculate angle between three points
    private double calculateAngle(
            NormalizedLandmark point1,
            NormalizedLandmark point2,
            NormalizedLandmark point3) {

        double angle = Math.toDegrees(
                Math.atan2(
                        point3.y() - point2.y(),
                        point3.x() - point2.x()
                )
                        -
                        Math.atan2(
                                point1.y() - point2.y(),
                                point1.x() - point2.x()
                        )
        );

        angle = Math.abs(angle);

        if (angle > 180) {
            angle = 360 - angle;
        }

        return angle;
    }


    private void startCamera() {

        PreviewView camerascreen =
                findViewById(R.id.cameraView);

        Preview previewObj =
                new Preview.Builder().build();

        previewObj.setSurfaceProvider(
                camerascreen.getSurfaceProvider());

        CameraSelector cameraselector =
                CameraSelector.DEFAULT_FRONT_CAMERA;

        ImageAnalysis imageAnalysis =
                new ImageAnalysis.Builder()
                        .setBackpressureStrategy(
                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

        imageAnalysis.setAnalyzer(
                cameraExecutor,
                image -> {

                    try {

                        Log.d(
                                "CameraRotation",
                                "Rotation: " +
                                        image.getImageInfo()
                                                .getRotationDegrees()
                        );

                        Bitmap bitmap =
                                image.toBitmap();

                        MPImage mpImage =
                                new BitmapImageBuilder(bitmap)
                                        .build();

                        long timestamp =
                                System.nanoTime() / 1_000_000;

                        ImageProcessingOptions imageProcessingOptions =
                                ImageProcessingOptions.builder()
                                        .setRotationDegrees(
                                                image.getImageInfo()
                                                        .getRotationDegrees()
                                        )
                                        .build();

                        posemarker.detectAsync(
                                mpImage,
                                imageProcessingOptions,
                                timestamp
                        );

                    } catch (Exception e) {

                        Log.e(
                                "MediaPipe",
                                "Failed while sending camera frame to MediaPipe",
                                e
                        );

                        runOnUiThread(() ->
                                bodyStatus.setText(
                                        R.string.MediaPiperror));

                    } finally {

                        image.close();
                    }
                });

        ListenableFuture<ProcessCameraProvider>
                cameraproviderfuture =
                ProcessCameraProvider.getInstance(this);

        cameraproviderfuture.addListener(() -> {

            try {

                ProcessCameraProvider cameraprovider =
                        cameraproviderfuture.get();

                cameraprovider.unbindAll();

                cameraprovider.bindToLifecycle(
                        this,
                        cameraselector,
                        previewObj,
                        imageAnalysis
                );

            } catch (ExecutionException |
                     InterruptedException e) {

                e.printStackTrace();
            }

        }, ContextCompat.getMainExecutor(this));
    }


    private SkeletonOverlayView skeletonOverlay;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_camera);

        voiceAssistant =
                new VoiceAssistant(this);

        voiceAssistant.initialize();

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        repCounter =
                findViewById(R.id.repCounter);

        repCounter.setText(
                getString(
                        R.string.beginningcount,
                        repCount
                )
        );

        skeletonOverlay =
                findViewById(R.id.skeletonOverlay);

        cameraExecutor =
                Executors.newSingleThreadExecutor();

        bodyStatus =
                findViewById(R.id.CHECK);

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {

            setupPoseLandmarker();
            startCamera();

        } else {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    101
            );
        }

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.camerascreen),
                (v, insets) -> {

                    Insets systemBars =
                            insets.getInsets(
                                    WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                });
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

        if (requestCode == 101 &&
                grantResults.length > 0 &&
                grantResults[0] ==
                        PackageManager.PERMISSION_GRANTED) {

            setupPoseLandmarker();
            startCamera();

        } else {

            finish();
        }
    }


    @Override
    protected void onDestroy() {

        super.onDestroy();

        if (posemarker != null) {
            posemarker.close();
        }

        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
    }
}

