package com.ridvan.fitx;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.ExecutionException;

public class cameraActivity extends AppCompatActivity {
    private void startCamera(){
        PreviewView camerascreen=findViewById(R.id.cameraView);
        Preview previewObj=new Preview.Builder().build();
        previewObj.setSurfaceProvider(camerascreen.getSurfaceProvider());
        CameraSelector cameraselector=CameraSelector.DEFAULT_FRONT_CAMERA;
        ListenableFuture<ProcessCameraProvider>cameraproviderfuture=ProcessCameraProvider.getInstance(this);

        cameraproviderfuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraprovider=cameraproviderfuture.get();
                cameraprovider.unbindAll();
                cameraprovider.bindToLifecycle(this,cameraselector,previewObj);
            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            }
        },ContextCompat.getMainExecutor(this));

    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_camera);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {

            startCamera();

        } else {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    101
            );
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.camerascreen), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResultsequest){
        super.onRequestPermissionsResult(requestCode,permissions,grantResultsequest);
        if(requestCode==101 && grantResultsequest.length >0 && grantResultsequest[0]==PackageManager.PERMISSION_GRANTED){
            startCamera();
            }else{
            finish();
        }
    }
    }

