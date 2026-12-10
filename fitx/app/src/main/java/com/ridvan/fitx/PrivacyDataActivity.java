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
import android.graphics.Color;
import android.os.CancellationSignal;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.view.View;

import androidx.activity.OnBackPressedCallback;

public class PrivacyDataActivity extends AppCompatActivity {

    private static final String PROFILE_PHOTO =
            "fitx_profile_photo.jpg";

    private TextView cameraPermissionStatus;
    private TextView notificationPermissionStatus;
    private TextView savedPhotoStatus;

    private String privacyUserUid;
    private TextView activityPermissionStatus;
    // =====================================
// ACCOUNT DELETION STATE
// =====================================

    private boolean deletionBusy = false;

    private AlertDialog deletionProgressDialog;

    private TextView deletionProgressMessage;

    private CancellationSignal deletionGoogleCancellation;

    private static final int COLOR_DELETE_RED =
            Color.parseColor("#FF7777");

// Keep disabled until final recovery safeguards
// and integration testing are ready.

    private static final boolean ACCOUNT_DELETION_ENABLED =
            true;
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
                .setOnClickListener(v -> {

                    if (!deletionBusy) {

                        finish();
                    }
                });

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
        // ONLINE DATA INFORMATION

        findViewById(R.id.privacyOnlineDataRow)
                .setOnClickListener(v -> showOnlineDataInfo());

        // ACTIVITY RECOGNITION PERMISSION

        activityPermissionStatus =
                findViewById(R.id.privacyActivityStatus);

        findViewById(R.id.privacyActivityPermissionRow)
                .setOnClickListener(v -> openAppSettings());
        // ACCOUNT DELETION

        findViewById(R.id.privacyDeleteAccountRow)
                .setOnClickListener(
                        v -> confirmAccountDeletion()
                );

// PREVENT BACK NAVIGATION DURING DELETION

        getOnBackPressedDispatcher().addCallback(
                this,

                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        if (!deletionBusy) {

                            finish();
                        }
                    }
                }
        );

        setupWindowInsets();
    }

    // =====================================
    // ACCOUNT OWNERSHIP VALIDATION
    // =====================================

// =====================================
// ACCOUNT OWNERSHIP VALIDATION
// =====================================

    private boolean isCurrentPrivacyUser() {

        return AccountDeletionState.isAccountActive(
                this,
                privacyUserUid
        );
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

        if (deletionBusy) {

            return;
        }

        if (AccountDeletionState.isDeleting(
                this,
                privacyUserUid
        )) {

            openAccountDeletionRecovery();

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

        // CAMERA PERMISSION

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

        // ACTIVITY RECOGNITION PERMISSION

        if (Build.VERSION.SDK_INT >= 29) {

            boolean activityAllowed =
                    ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.ACTIVITY_RECOGNITION
                    ) == PackageManager.PERMISSION_GRANTED;

            activityPermissionStatus.setText(
                    activityAllowed
                            ? "Activity access: Allowed"
                            : "Activity access: Not allowed"
            );

        } else {

            activityPermissionStatus.setText(
                    "Separate permission not required"
            );
        }

        // NOTIFICATION PERMISSION

        boolean notificationsEnabled =
                NotificationManagerCompat.from(this)
                        .areNotificationsEnabled();

        if (Build.VERSION.SDK_INT >= 33) {

            notificationsEnabled =
                    notificationsEnabled

                            && ContextCompat.checkSelfPermission(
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

                "FitX follows an offline-first approach. "
                        + "Most fitness information is stored "
                        + "within the application's private "
                        + "storage on your device.\n\n"

                        + "Locally stored information includes:\n\n"

                        + "• Height and weight range\n"
                        + "• Fitness experience and abilities\n"
                        + "• Private profile photograph\n"
                        + "• Workout history and personal records\n"
                        + "• Steps and estimated calories\n"
                        + "• XP, levels, streaks and trophies\n"
                        + "• Workout preferences and schedules\n"
                        + "• Reminder and notification history\n\n"

                        + "Local information is stored separately "
                        + "for each FitX account.\n\n"

                        + "Selected public profile information "
                        + "and weekly trophy points are also "
                        + "synchronized online for the leaderboard.\n\n"

                        + "Logging out does not delete your "
                        + "locally stored information.\n\n"

                        + "FitX does not provide cloud restoration "
                        + "of your private workout history. "
                        + "Uninstalling the application or clearing "
                        + "its storage may permanently erase "
                        + "your local progress."
        );
    }
    private void showOnlineDataInfo() {

        showInformationDialog(

                "Online Data & Leaderboard",

                "FitX uses Firebase Authentication "
                        + "to manage account registration, "
                        + "sign-in and email verification.\n\n"

                        + "Cloud Firestore stores selected "
                        + "information required for the "
                        + "global leaderboard.\n\n"

                        + "This includes:\n\n"

                        + "• Firebase account identifier\n"
                        + "• FitX username\n"
                        + "• Selected public avatar\n"
                        + "• Lifetime fitness level\n"
                        + "• Weekly trophy points\n"
                        + "• Weekly competition identifier\n"
                        + "• Last synchronization timestamp\n\n"

                        + "Other verified FitX users can view "
                        + "leaderboard information, including "
                        + "your username, avatar, level "
                        + "and weekly score.\n\n"

                        + "Your email address and private profile "
                        + "photograph are not included in "
                        + "leaderboard documents.\n\n"

                        + "FitX reuses your leaderboard record "
                        + "each week instead of maintaining "
                        + "a permanent history of weekly rankings.\n\n"

                        + "Changes made offline are synchronized "
                        + "when internet access becomes available "
                        + "and FitX performs synchronization."
        );
    }
    // =====================================
    // CAMERA / MEDIAPIPE INFORMATION
    // =====================================

    private void showPoseInfo() {

        showInformationDialog(

                "Camera & Pose Detection",

                "FitX uses CameraX and MediaPipe Pose "
                        + "to analyze body movements during "
                        + "supported exercises.\n\n"

                        + "The pose detection system identifies "
                        + "body landmarks to estimate joint "
                        + "positions, count repetitions and "
                        + "provide exercise feedback.\n\n"

                        + "The camera may also be used when "
                        + "you choose to take a private "
                        + "profile photograph.\n\n"

                        + "Workout video recording is not "
                        + "a feature of FitX.\n\n"

                        + "You can revoke camera permission "
                        + "through Android Settings at any time.\n\n"

                        + "Camera-based workouts will require "
                        + "camera access to function."
        );
    }

    // =====================================
    // PRIVACY OVERVIEW
    // =====================================

    private void showPrivacyOverview() {

        showInformationDialog(

                "Privacy Overview",

                "FitX is designed around offline-first "
                        + "fitness tracking and minimal "
                        + "online data storage.\n\n"

                        + "ACCOUNT INFORMATION\n\n"

                        + "Firebase Authentication manages "
                        + "your FitX account and sign-in.\n\n"

                        + "PRIVATE FITNESS INFORMATION\n\n"

                        + "Your private fitness information, "
                        + "workout history, personal photograph "
                        + "and preferences are stored locally "
                        + "within the application.\n\n"

                        + "PUBLIC PROFILE INFORMATION\n\n"

                        + "Your username, selected avatar, "
                        + "level and weekly trophy points "
                        + "are synchronized with Cloud Firestore "
                        + "to support global competition.\n\n"

                        + "PERMISSION CONTROL\n\n"

                        + "You can manage camera access, "
                        + "activity recognition and notification "
                        + "permissions through Android Settings.\n\n"

                        + "DATA MANAGEMENT\n\n"

                        + "Logging out retains local progress. "
                        + "Clearing application storage removes "
                        + "local information but does not "
                        + "delete your Firebase account or "
                        + "its online records.\n\n"

                        + "This overview summarizes FitX's "
                        + "current data handling practices."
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
    // =====================================
// CONFIRM PERMANENT ACCOUNT DELETION
// =====================================

    private void confirmAccountDeletion() {

        if (deletionBusy
                || !isCurrentPrivacyUser()) {

            return;
        }

        if (!ACCOUNT_DELETION_ENABLED) {

            showInformationDialog(
                    "Delete Account",
                    "Account deletion is currently "
                            + "being prepared for the "
                            + "next FitX release."
            );

            return;
        }

        if (!NetworkUtils.hasInternet(this)) {

            showInformationDialog(
                    "Internet Required",
                    "Connect to the internet to "
                            + "delete your FitX account."
            );

            return;
        }

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )

                        .setTitle("Delete Your Account?")

                        .setMessage(

                                "This action cannot be undone.\n\n"

                                        + "The following information "
                                        + "will be removed:\n\n"

                                        + "• Your FitX authentication account\n"
                                        + "• Online profile and leaderboard entry\n"
                                        + "• Locally stored XP and levels\n"
                                        + "• Streaks and trophies\n"
                                        + "• Workout history and records\n"
                                        + "• Activity and calorie history\n"
                                        + "• Profile photo and fitness preferences\n\n"

                                        + "Local information on other devices "
                                        + "will not automatically be erased.\n\n"

                                        + "A minimal deletion protection record "
                                        + "will be retained to prevent your "
                                        + "deleted profile from being recreated.\n\n"

                                        + "You must verify your identity "
                                        + "before continuing."
                        )

                        .setNegativeButton(
                                "Cancel",
                                null
                        )

                        .setPositiveButton(
                                "Continue",

                                (d, which) ->
                                        showDeletionVerificationOptions()
                        )

                        .create();

        dialog.show();

        dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
        ).setTextColor(COLOR_DELETE_RED);

        dialog.getButton(
                AlertDialog.BUTTON_NEGATIVE
        ).setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_green
                )
        );
    }
    // =====================================
// SELECT AUTHENTICATION METHOD
// =====================================

    private void showDeletionVerificationOptions() {

        if (!isCurrentPrivacyUser()
                || deletionBusy) {

            return;
        }

        boolean passwordSupported =
                AccountReauthenticationManager
                        .supportsPassword();

        boolean googleSupported =
                AccountReauthenticationManager
                        .supportsGoogle();

        if (passwordSupported && googleSupported) {

            String[] options = {

                    "Verify with password",

                    "Verify with Google"
            };

            AlertDialog dialog =
                    new AlertDialog.Builder(
                            this,
                            R.style.FitXPhotoDialogTheme
                    )
                            .setTitle("Confirm Your Identity")

                            .setItems(
                                    options,

                                    (d, which) -> {

                                        if (which == 0) {

                                            showDeletionPasswordDialog();

                                        } else {

                                            verifyDeletionWithGoogle();
                                        }
                                    }
                            )

                            .setNegativeButton(
                                    "Cancel",
                                    null
                            )

                            .create();

            applyMintButtons(dialog);

            dialog.show();

        } else if (passwordSupported) {

            showDeletionPasswordDialog();

        } else if (googleSupported) {

            verifyDeletionWithGoogle();

        } else {

            showInformationDialog(
                    "Verification Unavailable",
                    "No supported authentication "
                            + "method was found."
            );
        }
    }
    // =====================================
// PASSWORD VERIFICATION
// =====================================

    private void showDeletionPasswordDialog() {

        if (deletionBusy
                || !isCurrentPrivacyUser()) {

            return;
        }

        EditText passwordInput =
                new EditText(this);

        passwordInput.setSingleLine(true);

        passwordInput.setHint(
                "Enter your password"
        );

        passwordInput.setSaveEnabled(false);

        passwordInput.setInputType(

                InputType.TYPE_CLASS_TEXT

                        | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        LinearLayout container =
                new LinearLayout(this);

        container.setOrientation(
                LinearLayout.VERTICAL
        );

        container.setPadding(
                deletionDp(24),
                deletionDp(8),
                deletionDp(24),
                deletionDp(8)
        );

        container.addView(

                passwordInput,

                new LinearLayout.LayoutParams(

                        LinearLayout.LayoutParams.MATCH_PARENT,

                        LinearLayout.LayoutParams.WRAP_CONTENT
                )
        );

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )

                        .setTitle("Confirm Your Password")

                        .setMessage(
                                "Enter your current password "
                                        + "to verify your identity."
                        )

                        .setView(container)

                        .setNegativeButton(
                                "Cancel",
                                null
                        )

                        .setPositiveButton(
                                "Verify",
                                null
                        )

                        .create();

        applyMintButtons(dialog);

        dialog.show();

        dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
        ).setOnClickListener(v -> {

            String password =
                    passwordInput.getText()
                            .toString();

            if (password.isEmpty()) {

                passwordInput.setError(
                        "Enter your password"
                );

                return;
            }

            passwordInput.setText("");

            dialog.dismiss();

            showDeletionProgress(
                    "Verifying your identity..."
            );

            AccountReauthenticationManager
                    .reauthenticateWithPassword(

                            this,

                            privacyUserUid,

                            password,

                            createDeletionVerificationCallback()
                    );
        });
    }
    // =====================================
// GOOGLE VERIFICATION
// =====================================

    private void verifyDeletionWithGoogle() {

        if (deletionBusy
                || !isCurrentPrivacyUser()) {

            return;
        }

        showDeletionProgress(
                "Verifying your Google account..."
        );

        deletionGoogleCancellation =
                AccountReauthenticationManager
                        .reauthenticateWithGoogle(

                                this,

                                privacyUserUid,

                                createDeletionVerificationCallback()
                        );
    }
    // =====================================
// IDENTITY VERIFICATION CALLBACK
// =====================================

    private AccountReauthenticationManager.Callback
    createDeletionVerificationCallback() {

        return new AccountReauthenticationManager.Callback() {

            @Override
            public void onSuccess(String uid) {

                if (!canUpdateDeletionUI()) {

                    return;
                }

                dismissDeletionProgress();

                if (!isCurrentPrivacyUser()
                        || !privacyUserUid.equals(uid)) {

                    return;
                }

                showFinalDeletionConfirmation(uid);
            }

            @Override
            public void onFailure(String message) {

                if (!canUpdateDeletionUI()) {

                    return;
                }

                dismissDeletionProgress();

                Toast.makeText(

                        PrivacyDataActivity.this,

                        message,

                        Toast.LENGTH_LONG

                ).show();
            }

            @Override
            public void onCancelled() {

                if (!canUpdateDeletionUI()) {

                    return;
                }

                dismissDeletionProgress();

                Toast.makeText(

                        PrivacyDataActivity.this,

                        "Verification cancelled",

                        Toast.LENGTH_SHORT

                ).show();
            }
        };
    }
    // =====================================
// FINAL IRREVERSIBLE CONFIRMATION
// =====================================

    private void showFinalDeletionConfirmation(
            String uid) {

        if (!ACCOUNT_DELETION_ENABLED
                || !isCurrentPrivacyUser()
                || !privacyUserUid.equals(uid)) {

            return;
        }

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )

                        .setTitle("Permanently Delete Account")

                        .setMessage(

                                "Your identity has been verified.\n\n"

                                        + "Are you sure you want to "
                                        + "permanently delete your "
                                        + "FitX account?\n\n"

                                        + "This action cannot be reversed."
                        )

                        .setNegativeButton(
                                "Cancel",
                                null
                        )

                        .setPositiveButton(
                                "Delete Account",

                                (d, which) ->
                                        startPermanentDeletion(uid)
                        )

                        .create();

        dialog.show();

        dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
        ).setTextColor(COLOR_DELETE_RED);

        dialog.getButton(
                AlertDialog.BUTTON_NEGATIVE
        ).setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.fitx_green
                )
        );
    }
    // =====================================
// START PERMANENT ACCOUNT DELETION
// =====================================

    private void startPermanentDeletion(
            String uid) {

        if (!ACCOUNT_DELETION_ENABLED
                || deletionBusy
                || !isCurrentPrivacyUser()
                || !privacyUserUid.equals(uid)) {

            return;
        }

        showDeletionProgress(
                "Preparing account deletion..."
        );

        AccountDeletionManager.deleteVerifiedAccount(

                this,

                uid,

                new AccountDeletionManager.Callback() {

                    @Override
                    public void onProgress(
                            String message) {

                        if (!canUpdateDeletionUI()) {

                            return;
                        }

                        if (deletionProgressMessage != null) {

                            deletionProgressMessage
                                    .setText(message);
                        }
                    }

                    @Override
                    public void onSuccess() {

                        if (!canUpdateDeletionUI()) {

                            return;
                        }

                        dismissDeletionProgress();

                        Toast.makeText(

                                PrivacyDataActivity.this,

                                "Your FitX account has been deleted.",

                                Toast.LENGTH_LONG

                        ).show();

                        returnToAuthenticationAfterDeletion();
                    }

                    @Override
                    public void onFailure(
                            String message) {

                        if (!canUpdateDeletionUI()) {

                            return;
                        }

                        dismissDeletionProgress();

                        Toast.makeText(

                                PrivacyDataActivity.this,

                                message,

                                Toast.LENGTH_LONG

                        ).show();

                        if (AccountDeletionState.isDeleting(

                                PrivacyDataActivity.this,

                                uid

                        ) || AccountDeletionManager.needsLocalRecovery(

                                PrivacyDataActivity.this

                        )) {

                            openAccountDeletionRecovery();

                            return;
                        }

                        if (!isCurrentPrivacyUser()) {

                            returnToAuthenticationAfterDeletion();
                        }
                    }
                }
        );
    }
    // =====================================
// ACCOUNT DELETION PROGRESS
// =====================================

    private void showDeletionProgress(
            String message) {

        dismissDeletionProgress();

        deletionBusy = true;

        LinearLayout container =
                new LinearLayout(this);

        container.setOrientation(
                LinearLayout.HORIZONTAL
        );

        container.setGravity(
                android.view.Gravity.CENTER_VERTICAL
        );

        container.setPadding(
                deletionDp(24),
                deletionDp(24),
                deletionDp(24),
                deletionDp(24)
        );

        ProgressBar progress =
                new ProgressBar(this);

        progress.setIndeterminate(true);

        progress.setIndeterminateTintList(

                android.content.res.ColorStateList.valueOf(

                        ContextCompat.getColor(
                                this,
                                R.color.fitx_green
                        )
                )
        );

        container.addView(

                progress,

                new LinearLayout.LayoutParams(
                        deletionDp(36),
                        deletionDp(36)
                )
        );

        deletionProgressMessage =
                new TextView(this);

        deletionProgressMessage.setText(message);

        deletionProgressMessage.setTextSize(15f);

        deletionProgressMessage.setTextColor(

                ContextCompat.getColor(
                        this,
                        R.color.fitx_text_primary
                )
        );

        LinearLayout.LayoutParams textParams =
                new LinearLayout.LayoutParams(

                        0,

                        LinearLayout.LayoutParams.WRAP_CONTENT,

                        1f
                );

        textParams.leftMargin = deletionDp(18);

        container.addView(
                deletionProgressMessage,
                textParams
        );

        deletionProgressDialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )

                        .setTitle("Please Confirm Account Operation")

                        .setView(container)

                        .setCancelable(false)

                        .create();

        deletionProgressDialog
                .setCanceledOnTouchOutside(false);

        deletionProgressDialog.show();
    }
    private void dismissDeletionProgress() {

        deletionBusy = false;

        if (deletionProgressDialog != null) {

            deletionProgressDialog.dismiss();

            deletionProgressDialog = null;
        }

        deletionProgressMessage = null;
    }
    private boolean canUpdateDeletionUI() {

        return !isFinishing()
                && !isDestroyed();
    }


    private int deletionDp(int value) {

        return Math.round(

                value

                        * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }
    // =====================================
// OPEN ACCOUNT DELETION RECOVERY
// =====================================

    private void openAccountDeletionRecovery() {

        Intent intent = new Intent(

                this,

                AccountDeletionRecoveryActivity.class
        );

        intent.setFlags(

                Intent.FLAG_ACTIVITY_NEW_TASK

                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }
    // =====================================
// RETURN TO AUTHENTICATION
// =====================================

    private void returnToAuthenticationAfterDeletion() {

        Intent intent = new Intent(

                this,

                AuthActivity.class
        );

        intent.setFlags(

                Intent.FLAG_ACTIVITY_NEW_TASK

                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }
    // =====================================
// ACTIVITY CLEANUP
// =====================================

    @Override
    protected void onDestroy() {

        if (deletionGoogleCancellation != null) {

            deletionGoogleCancellation.cancel();

            deletionGoogleCancellation = null;
        }

        dismissDeletionProgress();

        super.onDestroy();
    }
}