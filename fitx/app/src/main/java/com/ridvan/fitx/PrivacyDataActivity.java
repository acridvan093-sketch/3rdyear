package com.ridvan.fitx;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;

public class PrivacyDataActivity extends AppCompatActivity {

    private static final String PROFILE_PHOTO =
            "fitx_profile_photo.jpg";

    private TextView cameraPermissionStatus;
    private TextView notificationPermissionStatus;
    private TextView savedPhotoStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_privacy_data);

        cameraPermissionStatus =
                findViewById(R.id.privacyCameraStatus);

        notificationPermissionStatus =
                findViewById(R.id.privacyNotificationStatus);

        savedPhotoStatus =
                findViewById(R.id.privacyPhotoStatus);

        findViewById(R.id.privacyBackButton)
                .setOnClickListener(v -> finish());

        findViewById(R.id.privacyLocalDataRow)
                .setOnClickListener(v -> showLocalDataInfo());

        findViewById(R.id.privacyCameraPermissionRow)
                .setOnClickListener(v -> openAppSettings());

        findViewById(R.id.privacyNotificationPermissionRow)
                .setOnClickListener(v -> openNotificationSettings());

        findViewById(R.id.privacyPoseInfoRow)
                .setOnClickListener(v -> showPoseInfo());

        findViewById(R.id.privacyRemovePhotoRow)
                .setOnClickListener(v -> confirmRemovePhoto());

        findViewById(R.id.privacyClearAllRow)
                .setOnClickListener(v -> confirmOpenClearDataSettings());

        findViewById(R.id.privacyOverviewRow)
                .setOnClickListener(v -> showPrivacyOverview());

        setupWindowInsets();
    }

    // =====================================
    // REFRESH PERMISSION & PHOTO STATUS
    // =====================================

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionStatus();
        refreshPhotoStatus();
    }

    private void refreshPermissionStatus() {

        boolean cameraAllowed =
                ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED;

        cameraPermissionStatus.setText(
                cameraAllowed
                        ? "Camera access: Allowed"
                        : "Camera access: Not allowed"
        );

        boolean notificationsEnabled =
                NotificationManagerCompat.from(this)
                        .areNotificationsEnabled();

        if (Build.VERSION.SDK_INT >= 33) {

            notificationsEnabled =
                    notificationsEnabled &&
                            ContextCompat.checkSelfPermission(
                                    this,
                                    Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED;
        }

        notificationPermissionStatus.setText(
                notificationsEnabled
                        ? "Notifications: Allowed"
                        : "Notifications: Not allowed"
        );
    }

    private void refreshPhotoStatus() {

        File photo = new File(
                getFilesDir(),
                PROFILE_PHOTO
        );

        savedPhotoStatus.setText(
                photo.isFile() && photo.length() > 0
                        ? "A saved profile photo is available"
                        : "No saved profile photo"
        );
    }

    // =====================================
    // OPEN ANDROID PERMISSION SETTINGS
    // =====================================

    private void openAppSettings() {

        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        );

        intent.setData(
                Uri.fromParts(
                        "package",
                        getPackageName(),
                        null
                )
        );

        startSettingsActivity(intent);
    }

    private void openNotificationSettings() {

        if (Build.VERSION.SDK_INT >= 26) {

            Intent intent = new Intent(
                    Settings.ACTION_APP_NOTIFICATION_SETTINGS
            );

            intent.putExtra(
                    Settings.EXTRA_APP_PACKAGE,
                    getPackageName()
            );

            try {
                startActivity(intent);
                return;

            } catch (ActivityNotFoundException |
                     SecurityException ignored) {

                // Fall back to app settings.
            }
        }

        openAppSettings();
    }

    private void startSettingsActivity(Intent intent) {

        try {
            startActivity(intent);

        } catch (ActivityNotFoundException |
                 SecurityException e) {

            Toast.makeText(
                    this,
                    "Unable to open Android Settings on this device",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    // =====================================
    // LOCAL DATA INFORMATION
    // =====================================

    private void showLocalDataInfo() {

        showInformationDialog(
                "Data Stored on This Device",

                "FitX saves your username, optional profile picture, "
                        + "Daily Quest progress (including XP and streaks), "
                        + "workout preferences, and reminder schedule locally.\n\n"

                        + "Your profile photo is saved in FitX's private "
                        + "app storage. This version does not require "
                        + "a FitX account."
        );
    }

    // =====================================
    // CAMERA / MEDIAPIPE INFORMATION
    // =====================================

    private void showPoseInfo() {

        showInformationDialog(
                "Camera & Pose Detection",

                "FitX uses the camera during workouts to detect "
                        + "body landmarks with MediaPipe Pose and provide "
                        + "rep counting and posture feedback.\n\n"

                        + "You can manage camera permission in Android "
                        + "Settings. Removing camera access may prevent "
                        + "camera-based workouts from functioning until "
                        + "permission is granted again."
        );
    }

    // =====================================
    // PRIVACY OVERVIEW
    // =====================================

    private void showPrivacyOverview() {

        showInformationDialog(
                "Privacy Overview",

                "In the current FitX version, profile details, "
                        + "workout progress, and selected preferences "
                        + "are kept in local app storage.\n\n"

                        + "Camera frames are processed for pose "
                        + "detection during workouts. FitX does not "
                        + "provide a workout video-recording feature "
                        + "in this version.\n\n"

                        + "Reminders use Android notifications. "
                        + "You may review or change app permissions "
                        + "in your device settings.\n\n"

                        + "This is an in-app feature overview; a public "
                        + "release will require a verified privacy policy."
        );
    }

    // =====================================
    // REMOVE SAVED PROFILE PHOTO
    // =====================================

    private void confirmRemovePhoto() {

        File photo = new File(
                getFilesDir(),
                PROFILE_PHOTO
        );

        if (!photo.isFile()) {

            Toast.makeText(
                    this,
                    "No profile photo to remove",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        showConfirmationDialog(
                "Remove Profile Photo?",

                "This will permanently remove the saved FitX profile "
                        + "photo. Your username, XP, streaks, and other "
                        + "settings will remain unchanged.",

                "Remove Photo",

                () -> {

                    if (photo.delete()) {

                        Toast.makeText(
                                this,
                                "Profile photo removed",
                                Toast.LENGTH_SHORT
                        ).show();

                    } else {

                        Toast.makeText(
                                this,
                                "Could not remove the photo",
                                Toast.LENGTH_SHORT
                        ).show();
                    }

                    refreshPhotoStatus();
                }
        );
    }

    // =====================================
    // CLEAR ALL APP DATA - SYSTEM CONTROL
    // =====================================

    private void confirmOpenClearDataSettings() {

        showConfirmationDialog(
                "Clear All FitX Data",

                "Android will open the FitX app information page. "
                        + "To erase locally stored FitX data, choose "
                        + "Storage (or Storage & cache), then "
                        + "Clear storage / Clear data.\n\n"

                        + "This can erase your profile, XP, streaks, "
                        + "and preferences. You cannot undo it from FitX.",

                "Open Settings",

                this::openAppSettings
        );
    }

    // =====================================
    // FITX DESIGN 3 DIALOGS
    // =====================================

    private void showInformationDialog(
            String title,
            String message) {

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle(title)
                        .setMessage(message)
                        .setPositiveButton("Got It", null)
                        .create();

        applyMintButtons(dialog);
        dialog.show();
    }

    private void showConfirmationDialog(
            String title,
            String message,
            String confirmLabel,
            Runnable onConfirm) {

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle(title)
                        .setMessage(message)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                confirmLabel,
                                (d, which) -> onConfirm.run()
                        )
                        .create();

        applyMintButtons(dialog);
        dialog.show();
    }

    private void applyMintButtons(AlertDialog dialog) {

        dialog.setOnShowListener(ignored -> {

            int green = ContextCompat.getColor(
                    this,
                    R.color.fitx_green
            );

            if (dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE) != null) {

                dialog.getButton(
                        AlertDialog.BUTTON_POSITIVE
                ).setTextColor(green);
            }

            if (dialog.getButton(
                    AlertDialog.BUTTON_NEGATIVE) != null) {

                dialog.getButton(
                        AlertDialog.BUTTON_NEGATIVE
                ).setTextColor(green);
            }
        });
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.privacyRoot),

                (view, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    view.setPadding(
                            bars.left,
                            bars.top,
                            bars.right,
                            bars.bottom
                    );

                    return insets;
                }
        );
    }
}
