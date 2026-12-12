package com.ridvan.fitx;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import android.os.CancellationSignal;
import android.util.Log;

import androidx.annotation.NonNull;

import androidx.credentials.CredentialManager;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ProfileActivity extends AppCompatActivity {

    // PROFILE STORAGE

    private static final String PREF_NAME = "fitx_profile";
    private static final String KEY_USERNAME = "username";
    private static final String DEFAULT_USERNAME = "Athlete";

    private static final String PHOTO_FILENAME =
            "fitx_profile_photo.jpg";

    private static final String STATE_CAMERA_PATH =
            "pending_camera_path";

    // PROFILE VIEWS

    private EditText usernameInput;
    private TextView displayName;
    private TextView avatarInitial;
    private ImageView profilePhotoImage;

    private ImageView leaderboardAvatarImage;
    private TextView leaderboardAvatarName;

    // BODY INFORMATION

    private TextView profileHeightValue;
    private TextView profileWeightValue;

    private String pendingCameraPath;
    private boolean savingPhoto = false;
    //LOGOUT
    private boolean isLoggingOut = false;
    private String profileUserUid;

    private static final String STATE_PROFILE_UID =
            "profile_user_uid";
    private static final Object PHOTO_STORAGE_LOCK =
            new Object();


    // GALLERY PHOTO PICKER

    private final ActivityResultLauncher<PickVisualMediaRequest>
            galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(),
            uri -> {
                if (uri != null) {
                    importProfilePhoto(uri, null);
                }
            }
    );

    // CAMERA PERMISSION

    private final ActivityResultLauncher<String>
            cameraPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {

                if (granted) {
                    openCamera();
                } else {
                    Toast.makeText(
                            this,
                            "Camera permission is required",
                            Toast.LENGTH_LONG
                    ).show();
                }
            }
    );

    // CAMERA RESULT

    private final ActivityResultLauncher<Intent>
            cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {

                File capturedFile =
                        pendingCameraPath == null
                                ? null
                                : new File(pendingCameraPath);

                pendingCameraPath = null;

                if (result.getResultCode() == Activity.RESULT_OK
                        && capturedFile != null
                        && capturedFile.isFile()
                        && capturedFile.length() > 0) {

                    importProfilePhoto(
                            Uri.fromFile(capturedFile),
                            capturedFile
                    );

                } else {

                    if (capturedFile != null) {
                        capturedFile.delete();
                    }

                    if (result.getResultCode() == Activity.RESULT_OK) {

                        Toast.makeText(
                                this,
                                "Could not read the photo",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
            }
    );

    // INITIALIZATION

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        // REQUIRE AUTHENTICATED USER

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null || !user.isEmailVerified()) {

            returnToAuthentication();

            return;
        }

        profileUserUid = user.getUid();

// Prevent restoring another account's profile screen.

        if (savedInstanceState != null) {

            String previousUid =
                    savedInstanceState.getString(
                            STATE_PROFILE_UID
                    );

            if (previousUid != null
                    && !previousUid.equals(profileUserUid)) {

                finish();

                return;
            }
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);

        if (savedInstanceState != null) {

            pendingCameraPath = savedInstanceState.getString(
                    STATE_CAMERA_PATH
            );
        }

        usernameInput =
                findViewById(R.id.profileUsernameInput);

        displayName =
                findViewById(R.id.profileDisplayName);

        avatarInitial =
                findViewById(R.id.profileAvatarInitial);

        profilePhotoImage =
                findViewById(R.id.profilePhotoImage);

        leaderboardAvatarImage =
                findViewById(R.id.profileLeaderboardAvatarImage);

        leaderboardAvatarName =
                findViewById(R.id.profileLeaderboardAvatarName);

        // BODY INFORMATION VIEWS

        profileHeightValue =
                findViewById(R.id.profileHeightValue);

        profileWeightValue =
                findViewById(R.id.profileWeightValue);

        findViewById(R.id.profileHeightRow)
                .setOnClickListener(view ->
                        FitnessSettingsDialogs.showHeightDialog(
                                this,
                                this::refreshBodyInformation
                        )
                );

        findViewById(R.id.profileWeightRow)
                .setOnClickListener(view ->
                        FitnessSettingsDialogs.showWeightDialog(
                                this,
                                this::refreshBodyInformation
                        )
                );

        // PRIMARY BOTTOM NAVIGATION

        setupNavigation();

        findViewById(R.id.saveProfileButton)
                .setOnClickListener(view -> saveProfile());

        findViewById(R.id.avatarEditButton)
                .setOnClickListener(view -> showPhotoOptions());

        findViewById(R.id.avatarCircle)
                .setOnClickListener(view -> showPhotoOptions());

        findViewById(R.id.profileLeaderboardAvatarRow)
                .setOnClickListener(view -> openAvatarSelection());

        findViewById(R.id.profileLogoutRow)
                .setOnClickListener(view -> showLogoutNotice());
        // PROFILE SETTINGS

        findViewById(R.id.profileWorkoutRow)
                .setOnClickListener(view ->
                        openProfileSettings(
                                WorkoutPreferencesActivity.class
                        )
                );

        findViewById(R.id.profileGoalsRow)
                .setOnClickListener(view ->
                        openProfileSettings(
                                DailyGoalsActivity.class
                        )
                );

        findViewById(R.id.profilePrivacyRow)
                .setOnClickListener(view ->
                        openProfileSettings(
                                PrivacyDataActivity.class
                        )
                );

        findViewById(R.id.profileAboutRow)
                .setOnClickListener(view ->
                        openProfileSettings(
                                AboutFitXActivity.class
                        )
                );

        loadProfile();
        updateLeaderboardAvatar();
        refreshBodyInformation();
        updateProgress();
        setupWindowInsets();
    }


    @Override
    protected void onResume() {

        super.onResume();

        if (isFinishing()
                || isDestroyed()
                || isLoggingOut) {

            return;
        }

        if (!isCurrentProfileUser()) {

            returnToAuthentication();

            return;
        }

        // Do not reload unsaved username text.

        updateLeaderboardAvatar();
        FirebaseSyncManager.requestSynchronization();
        refreshBodyInformation();

        updateProgress();
    }
    // =====================================
    // PRIMARY BOTTOM NAVIGATION
    // =====================================

    private void setupNavigation() {

        int selected = ContextCompat.getColor(
                this,
                R.color.fitx_navigation_selected
        );

        int unselected = ContextCompat.getColor(
                this,
                R.color.fitx_navigation_unselected
        );

        View homeSelection =
                findViewById(R.id.homeSelection);

        View leaderboardSelection =
                findViewById(R.id.leaderboardSelection);

        View settingsSelection =
                findViewById(R.id.settingsSelection);

        homeSelection.setBackground(null);

        leaderboardSelection.setBackground(null);

        settingsSelection.setBackgroundResource(
                R.drawable.bg_nav_selected
        );

        ImageView homeIcon =
                findViewById(R.id.homeIcon);

        ImageView leaderboardIcon =
                findViewById(R.id.leaderboardIcon);

        ImageView settingsIcon =
                findViewById(R.id.settingsIcon);

        TextView homeText =
                findViewById(R.id.homeText);

        TextView leaderboardText =
                findViewById(R.id.leaderboardText);

        TextView settingsText =
                findViewById(R.id.settingsText);

        homeIcon.setImageTintList(null);
        leaderboardIcon.setImageTintList(null);
        settingsIcon.setImageTintList(null);

        homeIcon.setColorFilter(unselected);
        homeText.setTextColor(unselected);

        leaderboardIcon.setColorFilter(unselected);
        leaderboardText.setTextColor(unselected);

        settingsIcon.setColorFilter(selected);
        settingsText.setTextColor(selected);

        View navHome =
                findViewById(R.id.navHome);

        View navLeaderboard =
                findViewById(R.id.navLeaderboard);

        View navSettings =
                findViewById(R.id.navSettings);

        navHome.setSelected(false);
        navLeaderboard.setSelected(false);
        navSettings.setSelected(true);

        navHome.setOnClickListener(view ->
                returnToMain(
                        LeaderboardActivity.DESTINATION_HOME
                )
        );

        navLeaderboard.setOnClickListener(view ->
                returnToMain("leaderboard")
        );

        navSettings.setOnClickListener(view -> {
            // Profile is already selected.
        });
    }

    private void returnToMain(String destination) {

        if (isLoggingOut || isFinishing()
                || isDestroyed()) {

            return;
        }

        if (!isCurrentProfileUser()) {

            returnToAuthentication();

            return;
        }

        if (savingPhoto) {

            Toast.makeText(
                    this,
                    "Please finish saving your profile photo",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        Intent result = new Intent();

        result.putExtra(
                LeaderboardActivity.EXTRA_DESTINATION,
                destination
        );

        setResult(RESULT_OK, result);

        finish();

        if (android.os.Build.VERSION.SDK_INT < 34) {

            overridePendingTransition(0, 0);
        }
    }
    // =====================================
    // PROFILE SETTINGS NAVIGATION
    // =====================================

    private void openProfileSettings(
            Class<?> destination) {

        if (isLoggingOut || isFinishing()
                || isDestroyed()) {

            return;
        }

        if (!isCurrentProfileUser()) {

            returnToAuthentication();

            return;
        }

        Intent intent = new Intent(
                this,
                destination
        );

        startActivity(intent);
    }
    // BODY INFORMATION

    private void refreshBodyInformation() {

        if (profileHeightValue == null
                || profileWeightValue == null) {

            return;
        }

        float height = FitnessPreferences.getHeightCm(this);

        if (height > 0) {

            profileHeightValue.setText(
                    FitnessSettingsDialogs.formatHeight(height)
                            + " cm"
            );

        } else {

            profileHeightValue.setText("Not set");
        }

        profileWeightValue.setText(
                FitnessPreferences.getWeightRangeLabel(this)
        );
    }

    // PUBLIC LEADERBOARD AVATAR

    private void openAvatarSelection() {

        Intent intent = new Intent(
                this,
                AvatarSelectionActivity.class
        );

        startActivity(intent);
    }

    private void updateLeaderboardAvatar() {

        if (leaderboardAvatarImage == null
                || leaderboardAvatarName == null) {

            return;
        }

        String avatarId =
                AvatarPreferences.getSelectedAvatarId(this);

        String avatarName =
                AvatarPreferences.getAvatarName(avatarId);

        int drawableId =
                AvatarPreferences.getDrawableResId(avatarId);

        leaderboardAvatarImage.setImageTintList(null);
        leaderboardAvatarImage.setImageResource(drawableId);
        leaderboardAvatarName.setText(avatarName);

        leaderboardAvatarImage.setContentDescription(
                "Current leaderboard avatar: " + avatarName
        );
    }

    // SAVE CAMERA STATE

    @Override
    protected void onSaveInstanceState(Bundle outState) {

        outState.putString(
                STATE_CAMERA_PATH,
                pendingCameraPath
        );

        outState.putString(
                STATE_PROFILE_UID,
                profileUserUid
        );

        super.onSaveInstanceState(outState);
    }
    // PROFILE PREFERENCES

    // =====================================
// ACCOUNT-SPECIFIC PROFILE PREFERENCES
// =====================================

    private SharedPreferences getProfilePreferences() {

        return UserStorage.getPreferencesForUser(
                this,
                PREF_NAME,
                profileUserUid
        );
    }

    private String getSavedUsername() {

        String username = getProfilePreferences().getString(
                KEY_USERNAME,
                DEFAULT_USERNAME
        );

        if (username == null || username.trim().isEmpty()) {
            return DEFAULT_USERNAME;
        }

        return username;
    }

    private File getProfilePhotoFile() {

        return UserStorage.getUserFile(
                this,
                PHOTO_FILENAME,
                profileUserUid
        );
    }

    // LOAD PROFILE

    private void loadProfile() {

        String username = getSavedUsername();

        usernameInput.setText(username);
        displayName.setText(username);

        String validationError =
                UsernameValidator.validate(username);

        if (validationError != null) {

            usernameInput.setError(
                    "Please update your username. "
                            + validationError
            );
        }

        updateAvatar();
    }

    // SAVE USERNAME

    private void saveProfile() {
        if (isLoggingOut || !isCurrentProfileUser()) {

            return;
        }

        String username =
                usernameInput.getText().toString();

        String validationError =
                UsernameValidator.validate(username);

        if (validationError != null) {

            usernameInput.setError(validationError);
            usernameInput.requestFocus();

            return;
        }

        usernameInput.setError(null);

        getProfilePreferences()
                .edit()
                .putString(KEY_USERNAME, username)
                .apply();

        displayName.setText(username);

        updateAvatar();

        Toast.makeText(
                this,
                "Profile saved successfully",
                Toast.LENGTH_SHORT
        ).show();

        usernameInput.clearFocus();

        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);

        if (keyboard != null) {

            keyboard.hideSoftInputFromWindow(
                    usernameInput.getWindowToken(),
                    0
            );
        }

        FirebaseSyncManager.requestSynchronization();
    }

    // PRIVATE PROFILE PHOTO

    private void updateAvatar() {

        String username = getSavedUsername();

        avatarInitial.setText(
                username.substring(0, 1)
                        .toUpperCase(Locale.getDefault())
        );

        File photoFile = getProfilePhotoFile();

        if (photoFile.exists() && photoFile.length() > 0) {

            Bitmap bitmap = BitmapFactory.decodeFile(
                    photoFile.getAbsolutePath()
            );

            if (bitmap != null) {

                profilePhotoImage.setImageBitmap(bitmap);
                profilePhotoImage.setVisibility(View.VISIBLE);
                avatarInitial.setVisibility(View.GONE);

                return;
            }
        }

        profilePhotoImage.setImageDrawable(null);
        profilePhotoImage.setVisibility(View.GONE);
        avatarInitial.setVisibility(View.VISIBLE);
    }

    // PRIVATE PHOTO OPTIONS

    private void showPhotoOptions() {

        if (savingPhoto) {

            Toast.makeText(
                    this,
                    "Photo is being saved",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        boolean hasPhoto = getProfilePhotoFile().isFile();

        String[] options = hasPhoto
                ? new String[]{
                "Take Photo",
                "Choose from Gallery",
                "Remove Photo"
        }
                : new String[]{
                "Take Photo",
                "Choose from Gallery"
        };

        ArrayAdapter<String> greenOptions =
                new ArrayAdapter<String>(
                        this,
                        android.R.layout.simple_list_item_1,
                        options
                ) {

                    @Override
                    public View getView(
                            int position,
                            View convertView,
                            ViewGroup parent) {

                        View item = super.getView(
                                position,
                                convertView,
                                parent
                        );

                        TextView optionText =
                                item.findViewById(android.R.id.text1);

                        optionText.setTextColor(
                                ContextCompat.getColor(
                                        ProfileActivity.this,
                                        R.color.fitx_green
                                )
                        );

                        return item;
                    }
                };

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle("Change Private Profile Picture")
                        .setAdapter(
                                greenOptions,
                                (choiceDialog, which) -> {

                                    if (which == 0) {
                                        checkCameraPermission();

                                    } else if (which == 1) {
                                        openGallery();

                                    } else if (which == 2 && hasPhoto) {
                                        confirmRemovePhoto();
                                    }
                                }
                        )
                        .setNegativeButton("Cancel", null)
                        .create();

        dialog.setOnShowListener(ignored -> {

            dialog.getButton(
                    DialogInterface.BUTTON_NEGATIVE
            ).setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_green
                    )
            );
        });

        dialog.show();
    }

    // OPEN GALLERY

    private void openGallery() {

        PickVisualMediaRequest request =
                new PickVisualMediaRequest.Builder()
                        .setMediaType(
                                ActivityResultContracts
                                        .PickVisualMedia
                                        .ImageOnly
                                        .INSTANCE
                        )
                        .build();

        galleryLauncher.launch(request);
    }

    // CAMERA PERMISSION

    private void checkCameraPermission() {

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED) {

            openCamera();

        } else {

            cameraPermissionLauncher.launch(
                    Manifest.permission.CAMERA
            );
        }
    }

    // OPEN DEVICE CAMERA

    private void openCamera() {

        if (!isCurrentProfileUser()) {

            return;
        }

        File cameraDirectory;

        try {

            cameraDirectory =
                    UserStorage.getUserCameraDirectory(
                            this,
                            profileUserUid
                    );

        } catch (IllegalStateException exception) {

            Toast.makeText(
                    this,
                    "Could not prepare camera storage",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        if (!cameraDirectory.exists()
                && !cameraDirectory.mkdirs()) {

            Toast.makeText(
                    this,
                    "Could not prepare camera storage",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        File cameraFile = null;

        try {

            cameraFile = File.createTempFile(
                    "fitx_capture_",
                    ".jpg",
                    cameraDirectory
            );

            Uri photoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".profileprovider",
                    cameraFile
            );

            pendingCameraPath = cameraFile.getAbsolutePath();

            Intent cameraIntent = new Intent(
                    MediaStore.ACTION_IMAGE_CAPTURE
            );

            cameraIntent.putExtra(
                    MediaStore.EXTRA_OUTPUT,
                    photoUri
            );

            cameraIntent.setClipData(
                    ClipData.newUri(
                            getContentResolver(),
                            "FitX profile photo",
                            photoUri
                    )
            );

            cameraIntent.addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );

            cameraLauncher.launch(cameraIntent);

        } catch (ActivityNotFoundException
                 | SecurityException
                 | IllegalArgumentException
                 | IOException exception) {

            if (cameraFile != null) {
                cameraFile.delete();
            }

            pendingCameraPath = null;

            Toast.makeText(
                    this,
                    "Unable to open the camera",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    // IMPORT AND SAVE PRIVATE PHOTO

// =====================================
// IMPORT AND SAVE ACCOUNT-SPECIFIC PHOTO
// =====================================

    private void importProfilePhoto(
            Uri sourceUri,
            File cameraTemporaryFile) {

        if (savingPhoto || isLoggingOut
                || !isCurrentProfileUser()) {

            if (cameraTemporaryFile != null) {
                cameraTemporaryFile.delete();
            }

            return;
        }

        // Capture the original account owner.

        final String ownerUid = profileUserUid;

        savingPhoto = true;

        new Thread(() -> {

            boolean saved = false;

            File temporaryPhoto = null;

            synchronized (PHOTO_STORAGE_LOCK) {

                try {

                    // VERIFY ACCOUNT BEFORE PROCESSING

                    if (!AccountDeletionState.isAccountActive(
                            this,
                            ownerUid
                    )) {

                        throw new IOException(
                                "Account is no longer active"
                        );
                    }

                    // CREATE ACCOUNT-SPECIFIC TEMPORARY FILE

                    temporaryPhoto = File.createTempFile(
                            "fitx_profile_pending_",
                            ".jpg",
                            UserStorage.getUserDirectory(
                                    this,
                                    ownerUid
                            )
                    );

                    Bitmap bitmap = decodePhoto(sourceUri);

                    try {

                        try (FileOutputStream output =
                                     new FileOutputStream(
                                             temporaryPhoto
                                     )) {

                            boolean compressed = bitmap.compress(
                                    Bitmap.CompressFormat.JPEG,
                                    88,
                                    output
                            );

                            if (!compressed) {

                                throw new IOException(
                                        "Image compression failed"
                                );
                            }
                        }

                    } finally {

                        bitmap.recycle();
                    }

                    // RECHECK ACCOUNT BEFORE SAVING

                    if (!AccountDeletionState.isAccountActive(
                            this,
                            ownerUid
                    )) {

                        throw new IOException(
                                "Profile photo save cancelled"
                        );
                    }

                    // SAVE TO ORIGINAL OWNER'S DIRECTORY

                    File destination =
                            UserStorage.getUserFile(
                                    this,
                                    PHOTO_FILENAME,
                                    ownerUid
                            );

                    if (!temporaryPhoto.renameTo(destination)) {

                        try (
                                InputStream input =
                                        new FileInputStream(
                                                temporaryPhoto
                                        );

                                OutputStream output =
                                        new FileOutputStream(
                                                destination
                                        )
                        ) {

                            byte[] buffer = new byte[8192];

                            int count;

                            while ((count = input.read(buffer))
                                    != -1) {

                                output.write(
                                        buffer,
                                        0,
                                        count
                                );
                            }
                        }
                    }

                    saved = true;

                } catch (Exception exception) {

                    Log.e(
                            "FitXProfile",
                            "Unable to save profile picture",
                            exception
                    );

                } finally {

                    // CLEAN UP TEMPORARY FILES

                    if (temporaryPhoto != null) {
                        temporaryPhoto.delete();
                    }

                    if (cameraTemporaryFile != null) {
                        cameraTemporaryFile.delete();
                    }
                }

            } // END PHOTO_STORAGE_LOCK

            final boolean photoSaved = saved;

            runOnUiThread(() -> {

                savingPhoto = false;

                // VERIFY ACCOUNT BEFORE UPDATING UI

                if (isFinishing()
                        || isDestroyed()
                        || isLoggingOut
                        || !isCurrentProfileUser()) {

                    return;
                }

                if (photoSaved) {

                    updateAvatar();

                    Toast.makeText(
                            this,
                            "Profile picture updated",
                            Toast.LENGTH_SHORT
                    ).show();

                } else {

                    Toast.makeText(
                            this,
                            "Unable to save this photo",
                            Toast.LENGTH_LONG
                    ).show();
                }
            });

        }).start();
    }
    // =====================================
// VERIFY PROFILE ACCOUNT
// =====================================

    private boolean isCurrentProfileUser() {

        return AccountDeletionState.isAccountActive(
                this,
                profileUserUid
        );
    }
    // DECODE AND RESIZE PRIVATE PHOTO

    private Bitmap decodePhoto(Uri uri) throws IOException {

        BitmapFactory.Options bounds =
                new BitmapFactory.Options();

        bounds.inJustDecodeBounds = true;

        try (InputStream input =
                     getContentResolver().openInputStream(uri)) {

            if (input == null) {
                throw new IOException("Cannot open image");
            }

            BitmapFactory.decodeStream(input, null, bounds);
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Unsupported image format");
        }

        int sampleSize = 1;

        int largestDimension = Math.max(
                bounds.outWidth,
                bounds.outHeight
        );

        while (largestDimension / sampleSize > 1400) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options =
                new BitmapFactory.Options();

        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap bitmap;

        try (InputStream input =
                     getContentResolver().openInputStream(uri)) {

            if (input == null) {
                throw new IOException("Cannot reopen image");
            }

            bitmap = BitmapFactory.decodeStream(
                    input,
                    null,
                    options
            );
        }

        if (bitmap == null) {
            throw new IOException("Could not decode image");
        }

        // CORRECT EXIF ORIENTATION

        int orientation = ExifInterface.ORIENTATION_NORMAL;

        try (InputStream input =
                     getContentResolver().openInputStream(uri)) {

            if (input != null) {

                ExifInterface exif = new ExifInterface(input);

                orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                );
            }

        } catch (IOException ignored) {
            // Continue without EXIF metadata.
        }

        Matrix matrix = new Matrix();

        switch (orientation) {

            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;

            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;

            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;

            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1, 1);
                break;

            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1, -1);
                break;

            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
                break;

            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
                break;
        }

        if (!matrix.isIdentity()) {

            Bitmap corrected = Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.getWidth(),
                    bitmap.getHeight(),
                    matrix,
                    true
            );

            if (corrected != bitmap) {
                bitmap.recycle();
            }

            bitmap = corrected;
        }

        // RESIZE PROFILE PHOTO

        int maxDimension = Math.max(
                bitmap.getWidth(),
                bitmap.getHeight()
        );

        if (maxDimension > 720) {

            float ratio = 720f / maxDimension;

            int width = Math.max(
                    1,
                    Math.round(bitmap.getWidth() * ratio)
            );

            int height = Math.max(
                    1,
                    Math.round(bitmap.getHeight() * ratio)
            );

            Bitmap scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    width,
                    height,
                    true
            );

            if (scaled != bitmap) {
                bitmap.recycle();
            }

            bitmap = scaled;
        }

        return bitmap;
    }

    // REMOVE PRIVATE PROFILE PHOTO

    private void confirmRemovePhoto() {

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle("Remove Profile Picture?")
                        .setMessage(
                                "Your profile will return to "
                                        + "showing the first letter "
                                        + "of your username."
                        )
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                "Remove",
                                (confirmation, which) -> removePhoto()
                        )
                        .create();

        dialog.setOnShowListener(ignored -> {

            int green = ContextCompat.getColor(
                    this,
                    R.color.fitx_green
            );

            dialog.getButton(
                    DialogInterface.BUTTON_NEGATIVE
            ).setTextColor(green);

            dialog.getButton(
                    DialogInterface.BUTTON_POSITIVE
            ).setTextColor(green);
        });

        dialog.show();
    }

    private void removePhoto() {

        File photoFile = getProfilePhotoFile();

        if (!photoFile.exists() || photoFile.delete()) {

            updateAvatar();

            Toast.makeText(
                    this,
                    "Profile picture removed",
                    Toast.LENGTH_SHORT
            ).show();

        } else {

            Toast.makeText(
                    this,
                    "Could not remove profile picture",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    // FITNESS PROGRESS
    private void updateProgress() {

        long totalXp = Math.max(
                0L,
                DailyQuestProgress.getTotalXp(this)
        );

        LevelManager.LevelProgress progress =
                LevelManager.calculate(totalXp);

        TextView levelText =
                findViewById(R.id.profileLevelText);

        TextView xpText =
                findViewById(R.id.profileXpText);

        TextView titleText =
                findViewById(R.id.profileTitleText);

        TextView levelProgressText =
                findViewById(R.id.profileLevelProgressText);

        ProgressBar xpProgressBar =
                findViewById(R.id.profileXpProgressBar);

        // Current level.

        levelText.setText(
                "Level " + progress.level
        );

        // Lifetime XP.

        xpText.setText(
                totalXp + " XP"
        );

        // Current title.

        titleText.setText(
                progress.title
        );

        // Progress towards the next level.

        xpProgressBar.setMax(
                progress.xpRequired
        );

        xpProgressBar.setProgress(
                progress.xpIntoLevel
        );

        levelProgressText.setText(
                progress.xpIntoLevel
                        + " / "
                        + progress.xpRequired
                        + " XP"
        );
    }


    // =====================================
// LOGOUT CONFIRMATION
// =====================================

    private void showLogoutNotice() {

        if (isLoggingOut) {
            return;
        }

        if (savingPhoto) {

            Toast.makeText(
                    this,
                    "Please finish saving your profile photo",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle("Log Out?")
                        .setMessage(
                                "Are you sure you want to log out "
                                        + "of your FitX account? "
                                        + "Your locally saved data "
                                        + "will not be deleted."
                        )
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                "Log Out",
                                (confirmation, which) -> performLogout()
                        )
                        .create();

        dialog.setOnShowListener(ignored -> {

            dialog.getButton(
                    DialogInterface.BUTTON_NEGATIVE
            ).setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_green
                    )
            );

            dialog.getButton(
                    DialogInterface.BUTTON_POSITIVE
            ).setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.fitx_error
                    )            );
        });

        dialog.show();
    }


// =====================================
// PERFORM FIREBASE LOGOUT
// =====================================

    private void performLogout() {

        if (isLoggingOut) {
            return;
        }

        isLoggingOut = true;

        findViewById(R.id.profileLogoutRow)
                .setEnabled(false);

        // Sign out of Firebase Authentication
        // Cancel the current user's reminders.

        DailyReminderScheduler.onUserLogout(this);

        // Reset camera and walking tracking boundaries.

        ActivityCaloriesManager.resetForAccountChange();
        FirebaseSyncManager.shutdown();

        // Sign out of Firebase Authentication.

        FirebaseAuth.getInstance().signOut();
        // Clear Google Credential Manager state

        CredentialManager credentialManager =
                CredentialManager.create(this);

        ClearCredentialStateRequest request =
                new ClearCredentialStateRequest();

        try {

            credentialManager.clearCredentialStateAsync(

                    request,

                    new CancellationSignal(),

                    ContextCompat.getMainExecutor(this),

                    new CredentialManagerCallback<
                            Void,
                            ClearCredentialException>() {

                        @Override
                        public void onResult(Void result) {

                            returnToAuthentication();
                        }

                        @Override
                        public void onError(
                                @NonNull ClearCredentialException e
                        ) {

                            Log.w(
                                    "FitXAuth",
                                    "Unable to clear credential state",
                                    e
                            );

                            // Firebase logout is already completed.

                            returnToAuthentication();
                        }
                    }
            );

        } catch (Exception e) {

            Log.w(
                    "FitXAuth",
                    "Credential Manager cleanup failed",
                    e
            );

            returnToAuthentication();
        }
    }


// =====================================
// RETURN TO AUTHENTICATION
// =====================================

    private void returnToAuthentication() {

        if (isFinishing() || isDestroyed()) {
            return;
        }

        Toast.makeText(
                this,
                "Logged out successfully",
                Toast.LENGTH_SHORT
        ).show();

        Intent intent = new Intent(
                ProfileActivity.this,
                AuthActivity.class
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }

    // WINDOW INSETS

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.profileRoot),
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
    // =====================================
// WAIT FOR PENDING PHOTO PROCESSING
// =====================================

    static void awaitPhotoStorageIdle() {

        synchronized (PHOTO_STORAGE_LOCK) {
            // Wait for existing photo processing
            // and temporary file cleanup to finish.
        }
    }
}