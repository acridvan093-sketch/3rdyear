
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

public class ProfileActivity extends AppCompatActivity {

    // PROFILE STORAGE

    private static final String PREF_NAME = "fitx_profile";
    private static final String KEY_USERNAME = "username";
    private static final String DEFAULT_USERNAME = "Athlete";

    private static final String PHOTO_FILENAME =
            "fitx_profile_photo.jpg";

    private static final String STATE_CAMERA_PATH =
            "pending_camera_path";

    // PRIVATE PROFILE VIEWS

    private EditText usernameInput;
    private TextView displayName;
    private TextView avatarInitial;
    private ImageView profilePhotoImage;

    // PUBLIC LEADERBOARD AVATAR

    private ImageView leaderboardAvatarImage;
    private TextView leaderboardAvatarName;

    private String pendingCameraPath;
    private boolean savingPhoto = false;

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

                    if (result.getResultCode()
                            == Activity.RESULT_OK) {

                        Toast.makeText(
                                this,
                                "Could not read the photo",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
            }
    );

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);

        if (savedInstanceState != null) {
            pendingCameraPath =
                    savedInstanceState.getString(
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

        findViewById(R.id.profileBackButton)
                .setOnClickListener(view -> finish());

        findViewById(R.id.saveProfileButton)
                .setOnClickListener(view -> saveProfile());

        findViewById(R.id.avatarEditButton)
                .setOnClickListener(view -> showPhotoOptions());

        findViewById(R.id.avatarCircle)
                .setOnClickListener(view -> showPhotoOptions());

        // OPEN PUBLIC AVATAR SELECTION

        findViewById(R.id.profileLeaderboardAvatarRow)
                .setOnClickListener(
                        view -> openAvatarSelection()
                );

        findViewById(R.id.profileLogoutRow)
                .setOnClickListener(view -> showLogoutNotice());

        loadProfile();
        updateLeaderboardAvatar();
        updateProgress();
        setupWindowInsets();
    }

    @Override
    protected void onResume() {

        super.onResume();

        // Refresh after returning from Avatar Selection.
        // Do not reload the username input because the
        // user may have unsaved text.

        updateLeaderboardAvatar();
        updateProgress();
    }

    // =====================================
    // PUBLIC LEADERBOARD AVATAR
    // =====================================

    private void openAvatarSelection() {

        Intent intent = new Intent(
                this,
                AvatarSelectionActivity.class
        );

        startActivity(intent);
    }

    private void updateLeaderboardAvatar() {

        if (leaderboardAvatarImage == null ||
                leaderboardAvatarName == null) {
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

    // =====================================
    // SAVE CAMERA STATE
    // =====================================

    @Override
    protected void onSaveInstanceState(Bundle outState) {

        outState.putString(
                STATE_CAMERA_PATH,
                pendingCameraPath
        );

        super.onSaveInstanceState(outState);
    }

    // =====================================
    // PROFILE PREFERENCES
    // =====================================

    private SharedPreferences getProfilePreferences() {

        return getSharedPreferences(
                PREF_NAME,
                MODE_PRIVATE
        );
    }

    private String getSavedUsername() {

        String username =
                getProfilePreferences().getString(
                        KEY_USERNAME,
                        DEFAULT_USERNAME
                );

        if (username == null ||
                username.trim().isEmpty()) {

            return DEFAULT_USERNAME;
        }

        return username;
    }

    private File getProfilePhotoFile() {

        return new File(
                getFilesDir(),
                PHOTO_FILENAME
        );
    }

    // =====================================
    // LOAD PROFILE
    // =====================================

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

    // =====================================
    // VALIDATE AND SAVE USERNAME
    // =====================================

    private void saveProfile() {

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

        finish();
    }

    // =====================================
    // PRIVATE PROFILE PHOTO
    // =====================================

    private void updateAvatar() {

        String username = getSavedUsername();

        avatarInitial.setText(
                username.substring(0, 1)
                        .toUpperCase(Locale.getDefault())
        );

        File photoFile = getProfilePhotoFile();

        if (photoFile.exists() &&
                photoFile.length() > 0) {

            Bitmap bitmap =
                    BitmapFactory.decodeFile(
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

    // =====================================
    // PRIVATE PHOTO OPTIONS
    // =====================================

    private void showPhotoOptions() {

        if (savingPhoto) {

            Toast.makeText(
                    this,
                    "Photo is being saved",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        boolean hasPhoto =
                getProfilePhotoFile().isFile();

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
                                item.findViewById(
                                        android.R.id.text1
                                );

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
                        .setTitle(
                                "Change Private Profile Picture"
                        )
                        .setAdapter(
                                greenOptions,
                                (choiceDialog, which) -> {

                                    if (which == 0) {

                                        checkCameraPermission();

                                    } else if (which == 1) {

                                        openGallery();

                                    } else if (which == 2 &&
                                            hasPhoto) {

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

    // =====================================
    // OPEN GALLERY
    // =====================================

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

    // =====================================
    // CAMERA PERMISSION
    // =====================================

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

    // =====================================
    // OPEN DEVICE CAMERA
    // =====================================

    private void openCamera() {

        File cameraDirectory =
                new File(getCacheDir(), "profile_camera");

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

            Uri photoUri =
                    FileProvider.getUriForFile(
                            this,
                            getPackageName()
                                    + ".profileprovider",
                            cameraFile
                    );

            pendingCameraPath =
                    cameraFile.getAbsolutePath();

            Intent cameraIntent =
                    new Intent(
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

        } catch (ActivityNotFoundException |
                 SecurityException |
                 IllegalArgumentException |
                 IOException exception) {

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

    // =====================================
    // IMPORT AND SAVE PRIVATE PHOTO
    // =====================================

    private void importProfilePhoto(
            Uri sourceUri,
            File cameraTemporaryFile) {

        if (savingPhoto) {
            return;
        }

        savingPhoto = true;

        new Thread(() -> {

            boolean saved = false;

            File temporaryPhoto = new File(
                    getFilesDir(),
                    "fitx_profile_pending.jpg"
            );

            try {

                Bitmap bitmap = decodePhoto(sourceUri);

                try {

                    try (FileOutputStream output =
                                 new FileOutputStream(
                                         temporaryPhoto
                                 )) {

                        boolean compressed =
                                bitmap.compress(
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

                File destination = getProfilePhotoFile();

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

                            output.write(buffer, 0, count);
                        }
                    }

                    temporaryPhoto.delete();
                }

                saved = true;

            } catch (Exception exception) {

                temporaryPhoto.delete();

            } finally {

                if (cameraTemporaryFile != null) {
                    cameraTemporaryFile.delete();
                }
            }

            boolean photoSaved = saved;

            runOnUiThread(() -> {

                savingPhoto = false;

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
    // DECODE AND RESIZE PRIVATE PHOTO
    // =====================================

    private Bitmap decodePhoto(Uri uri)
            throws IOException {

        BitmapFactory.Options bounds =
                new BitmapFactory.Options();

        bounds.inJustDecodeBounds = true;

        try (InputStream input =
                     getContentResolver()
                             .openInputStream(uri)) {

            if (input == null) {
                throw new IOException("Cannot open image");
            }

            BitmapFactory.decodeStream(input, null, bounds);
        }

        if (bounds.outWidth <= 0 ||
                bounds.outHeight <= 0) {

            throw new IOException("Unsupported image format");
        }

        int sampleSize = 1;

        int largestDimension =
                Math.max(bounds.outWidth, bounds.outHeight);

        while (largestDimension / sampleSize > 1400) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options =
                new BitmapFactory.Options();

        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap bitmap;

        try (InputStream input =
                     getContentResolver()
                             .openInputStream(uri)) {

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

        int orientation =
                ExifInterface.ORIENTATION_NORMAL;

        try (InputStream input =
                     getContentResolver()
                             .openInputStream(uri)) {

            if (input != null) {

                ExifInterface exif =
                        new ExifInterface(input);

                orientation =
                        exif.getAttributeInt(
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

            Bitmap corrected =
                    Bitmap.createBitmap(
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

        int maxDimension =
                Math.max(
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

            Bitmap scaled =
                    Bitmap.createScaledBitmap(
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

    // =====================================
    // REMOVE PRIVATE PROFILE PHOTO
    // =====================================

    private void confirmRemovePhoto() {

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle("Remove Profile Picture?")
                        .setMessage(
                                "Your profile will return to " +
                                        "showing the first letter " +
                                        "of your username."
                        )
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                "Remove",
                                (confirmation, which) ->
                                        removePhoto()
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

        if (!photoFile.exists() ||
                photoFile.delete()) {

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

    // =====================================
    // FITNESS PROGRESS
    // =====================================

    private void updateProgress() {

        int totalXp = Math.max(
                0,
                DailyQuestProgress.getTotalXp(this)
        );

        int level = 1;
        int remainingXp = totalXp;
        int xpCap = 100;

        while (remainingXp >= xpCap &&
                level < 10) {

            remainingXp -= xpCap;
            level++;
            xpCap += xpCap / 3;
        }

        TextView levelText =
                findViewById(R.id.profileLevelText);

        TextView xpText =
                findViewById(R.id.profileXpText);

        levelText.setText("Level " + level);
        xpText.setText(totalXp + " XP");
    }

    // =====================================
    // LOGOUT PLACEHOLDER
    // =====================================

    private void showLogoutNotice() {

        new AlertDialog.Builder(this)
                .setTitle("Log Out")
                .setMessage(
                        "Account login has not been " +
                                "implemented yet. Your profile " +
                                "and workout progress are " +
                                "stored locally and will not " +
                                "be deleted."
                )
                .setPositiveButton(
                        "OK",
                        (dialog, which) -> dialog.dismiss()
                )
                .show();
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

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
}
