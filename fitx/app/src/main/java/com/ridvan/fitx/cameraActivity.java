package com.ridvan.fitx;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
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
    private ExecutorService cameraExecutor;
    private void setupPoseLandmarker() {

        BaseOptions baseOptions = BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build();

        PoseLandmarker.PoseLandmarkerOptions.Builder optionsBuilder = PoseLandmarker.PoseLandmarkerOptions.builder().setBaseOptions(baseOptions).setRunningMode(RunningMode.LIVE_STREAM);
        optionsBuilder
                .setResultListener((result, inputImage) -> {

                    runOnUiThread(() ->
                            bodyStatus.setText(R.string.MediaPip));
            if (!result.landmarks().isEmpty()) {

                List<NormalizedLandmark> landmarks = result.landmarks().get(0);
                runOnUiThread(() ->
                        skeletonOverlay.setLandmarks(landmarks));

                int[] requiredLandmarks = {
                        0, 11, 12, 13, 14, 15, 16,
                        23, 24, 25, 26, 27, 28
                };

                boolean bodyVisible = true;

                for (int index : requiredLandmarks) {

                    NormalizedLandmark landmark = landmarks.get(index);

                    if (landmark.x() < 0.02f || landmark.x() > 0.98f ||
                            landmark.y() < 0.02f || landmark.y() > 0.98f) {

                        bodyVisible = false;
                        break;
                    }
                }

                if (bodyVisible) {
                    runOnUiThread(() ->
                            bodyStatus.setText(R.string.body_detected));
                } else {
                    runOnUiThread(() ->
                            bodyStatus.setText(R.string.move_back));
                }

            } else {

                runOnUiThread(() ->
                        bodyStatus.setText(R.string.no_body_detected));
            }
        }).setErrorListener(error -> {

                    runOnUiThread(() ->
                            bodyStatus.setText(R.string.MediaPiperror));

                    Log.e("MediaPipe", "PoseLandmarker error", error);
                });

        PoseLandmarker.PoseLandmarkerOptions options = optionsBuilder.build();
        posemarker = PoseLandmarker.createFromOptions(this, options);
    }

    private void startCamera(){

        PreviewView camerascreen=findViewById(R.id.cameraView);
        Preview previewObj=new Preview.Builder().build();
        previewObj.setSurfaceProvider(camerascreen.getSurfaceProvider());
        CameraSelector cameraselector=CameraSelector.DEFAULT_FRONT_CAMERA;

        ImageAnalysis imageAnalysis =
                new ImageAnalysis.Builder()
                        .setBackpressureStrategy(
                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
        imageAnalysis.setAnalyzer(cameraExecutor, image -> {
            try {
                Log.d("CameraRotation",
                        "Rotation: " + image.getImageInfo().getRotationDegrees());

                Bitmap bitmap = image.toBitmap();

                MPImage mpImage = new BitmapImageBuilder(bitmap).build();

                long timestamp = System.nanoTime() / 1_000_000;

                ImageProcessingOptions imageProcessingOptions =
                        ImageProcessingOptions.builder()
                                .setRotationDegrees(image.getImageInfo().getRotationDegrees())
                                .build();

                posemarker.detectAsync(
                        mpImage,
                        imageProcessingOptions,
                        timestamp
                );

            } catch (Exception e) {
                Log.e("MediaPipe", "Failed while sending camera frame to MediaPipe", e);

                runOnUiThread(() ->
                        bodyStatus.setText(R.string.MediaPiperror));

            } finally {
                image.close();
            }
        });
        ListenableFuture<ProcessCameraProvider>cameraproviderfuture=ProcessCameraProvider.getInstance(this);
        cameraproviderfuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraprovider=cameraproviderfuture.get();
                cameraprovider.unbindAll();
                cameraprovider.bindToLifecycle(this,cameraselector,previewObj,imageAnalysis);
            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        },ContextCompat.getMainExecutor(this));

    }
    private SkeletonOverlayView skeletonOverlay;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_camera);

        skeletonOverlay = findViewById(R.id.skeletonOverlay);
        cameraExecutor = Executors.newSingleThreadExecutor();
        bodyStatus = findViewById(R.id.CHECK);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)== PackageManager.PERMISSION_GRANTED) {
            setupPoseLandmarker();
            startCamera();

        } else {

            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 101);
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.camerascreen), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==101 && grantResults.length >0 && grantResults[0]==PackageManager.PERMISSION_GRANTED){
            setupPoseLandmarker();
            startCamera();
            }else{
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

