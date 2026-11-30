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

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;

public class PrivacyDataActivity extends AppCompatActivity {

    private static final String PROFILE_PHOTO =
            "fitx_profile_photo.jpg";

    private TextView cameraPermissionStatus;
    private TextView notificationPermissionStatus;
    private TextView savedPhotoStatus;

    private String privacyUserUid;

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

        privacyUserUid = user.getUid();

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
    // ACCOUNT OWNERSHIP VALIDATION
    // =====================================

    private boolean isCurrentPrivacyUser() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && privacyUserUid != null
                && privacyUserUid.equals(user.getUid());
    }

    // =====================================
    // REFRESH PERMISSION & PHOTO STATUS
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        if (isFinishing() || isDestroyed()) {

            return;
        }

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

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

    // =====================================
    // ACCOUNT-SPECIFIC PROFILE PHOTO
    // =====================================

    private void refreshPhotoStatus() {

        if (!isCurrentPrivacyUser()) {

            return;
        }

        File photo = UserStorage.getUserFile(
                this,
                PROFILE_PHOTO,
                privacyUserUid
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

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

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

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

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

                "FitX uses Firebase Authentication "
                        + "to manage your account.\n\n"

                        + "Your profile details, fitness information, "
                        + "workout progress, XP, streaks, trophies, "
                        + "personal records and preferences are "
                        + "stored locally on this device.\n\n"

                        + "Local workout data is stored separately "
                        + "for each FitX account.\n\n"

                        + "Logging out does not delete your "
                        + "saved local data.\n\n"

                        + "Local progress is not currently "
                        + "backed up to the FitX cloud."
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

                "FitX uses Firebase Authentication "
                        + "for account registration, sign-in "
                        + "and email verification.\n\n"

                        + "Your fitness information, profile photo, "
                        + "workout progress and preferences are "
                        + "stored separately for your account "
                        + "in local app storage.\n\n"

                        + "Camera frames are processed on the device "
                        + "for exercise detection and posture feedback. "
                        + "FitX does not provide a workout "
                        + "video-recording feature.\n\n"

                        + "Reminders use Android notifications. "
                        + "You can manage app permissions "
                        + "through Android Settings.\n\n"

                        + "This is an in-app privacy overview "
                        + "and not the complete privacy policy."
        );
    }

    // =====================================
    // REMOVE SAVED PROFILE PHOTO
    // =====================================

    private void confirmRemovePhoto() {

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

        File photo = UserStorage.getUserFile(
                this,
                PROFILE_PHOTO,
                privacyUserUid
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
                        + "photo for your current account. Your username, "
                        + "XP, streaks, and other settings will remain "
                        + "unchanged.",

                "Remove Photo",

                () -> {

                    if (!isCurrentPrivacyUser()) {

                        finish();

                        return;
                    }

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

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

        showConfirmationDialog(

                "Clear All FitX Data",

                "WARNING: Clearing FitX storage through "
                        + "Android Settings will erase locally "
                        + "stored data for ALL FitX accounts "
                        + "on this device.\n\n"

                        + "This includes profiles, photos, XP, "
                        + "streaks, trophies, workout history "
                        + "and preferences.\n\n"

                        + "This will also sign you out of FitX. "
                        + "Your Firebase account itself "
                        + "will not be deleted.\n\n"

                        + "Locally stored progress may be "
                        + "permanently lost.\n\n"

                        + "To continue, open Android Settings, "
                        + "select Storage or Storage & cache, "
                        + "then choose Clear storage.",

                "Open Settings",

                () -> {

                    if (!isCurrentPrivacyUser()) {

                        finish();

                        return;
                    }

                    openAppSettings();
                }
        );
    }

    // =====================================
    // FITX DESIGN 3 INFORMATION DIALOG
    // =====================================

    private void showInformationDialog(
            String title,
            String message) {

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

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

    // =====================================
    // FITX DESIGN 3 CONFIRMATION DIALOG
    // =====================================

    private void showConfirmationDialog(
            String title,
            String message,
            String confirmLabel,
            Runnable onConfirm) {

        if (!isCurrentPrivacyUser()) {

            finish();

            return;
        }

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
                                (d, which) -> {

                                    if (!isCurrentPrivacyUser()) {

                                        finish();

                                        return;
                                    }

                                    onConfirm.run();
                                }
                        )
                        .create();

        applyMintButtons(dialog);

        dialog.show();
    }

    // =====================================
    // APPLY MINT GREEN BUTTON COLORS
    // =====================================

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

                    Insets bars =
                            insets.getInsets(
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