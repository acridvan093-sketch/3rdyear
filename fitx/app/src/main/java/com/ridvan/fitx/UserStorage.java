package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.nio.charset.StandardCharsets;
import android.os.Build;
import java.util.HashSet;
import java.util.Set;

public final class UserStorage {

    // Prevent unnecessary object creation.

    private UserStorage() {
    }


    // =====================================
    // GET CURRENT USER UID
    // =====================================

    public static String getCurrentUserId() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {

            throw new IllegalStateException(
                    "No authenticated FitX user"
            );
        }

        return user.getUid();
    }
    // =====================================
// DELETE ACCOUNT-SPECIFIC PREFERENCES
// =====================================

    private static boolean deleteUserPreferences(
            Context context,
            String uid) {

        Context app = context.getApplicationContext();

        String suffix = "_user_" + getStorageId(uid);

        File preferencesDirectory = new File(
                app.getApplicationInfo().dataDir,
                "shared_prefs"
        );

        if (!preferencesDirectory.exists()) {
            return true;
        }

        File[] files = preferencesDirectory.listFiles();

        if (files == null) {
            return false;
        }

        Set<String> preferenceNames = new HashSet<>();

        for (File file : files) {

            String name = file.getName();

            if (name.endsWith(suffix + ".xml")) {

                preferenceNames.add(
                        name.substring(0, name.length() - 4)
                );

            } else if (name.endsWith(suffix + ".xml.bak")) {

                preferenceNames.add(
                        name.substring(0, name.length() - 8)
                );
            }
        }

        boolean success = true;

        for (String name : preferenceNames) {

            SharedPreferences preferences =
                    app.getSharedPreferences(
                            name,
                            Context.MODE_PRIVATE
                    );

            if (!preferences.edit().clear().commit()) {
                success = false;
                continue;
            }

            if (Build.VERSION.SDK_INT >= 24) {

                if (!app.deleteSharedPreferences(name)) {
                    success = false;
                }
            }
        }

        return success;
    }
    // =====================================
// DELETE PRIVATE ACCOUNT FILES
// =====================================

    private static boolean deleteUserFiles(
            Context context,
            String uid) {

        File usersDirectory = new File(
                context.getFilesDir(),
                "fitx_users"
        );

        File accountDirectory = new File(
                usersDirectory,
                getStorageId(uid)
        );

        return deleteRecursively(accountDirectory);
    }


// =====================================
// RECURSIVE FILE REMOVAL
// =====================================

    private static boolean deleteRecursively(File file) {

        if (!file.exists()) {
            return true;
        }

        boolean success = true;

        if (file.isDirectory()) {

            File[] children = file.listFiles();

            if (children == null) {
                return false;
            }

            for (File child : children) {

                if (!deleteRecursively(child)) {
                    success = false;
                }
            }
        }

        if (!file.delete() && file.exists()) {
            success = false;
        }

        return success;
    }
    // =====================================
// REMOVE ACCOUNT-SPECIFIC LOCAL STORAGE
// =====================================

    static synchronized boolean deleteUserData(
            Context context,
            String uid) {

        if (uid == null || uid.isEmpty()) {
            return false;
        }

        Context app = context.getApplicationContext();

        boolean preferencesDeleted =
                deleteUserPreferences(app, uid);

        boolean filesDeleted =
                deleteUserFiles(app, uid);

        return preferencesDeleted && filesDeleted;
    }


    // =====================================
    // CHECK AUTHENTICATION
    // =====================================

    public static boolean hasAuthenticatedUser() {

        return FirebaseAuth.getInstance()
                .getCurrentUser() != null;
    }


    // =====================================
    // GENERATE SAFE STORAGE IDENTIFIER
    // =====================================

    private static String getStorageId(String uid) {

        if (uid == null || uid.isEmpty()) {

            throw new IllegalArgumentException(
                    "Invalid user UID"
            );
        }

        return Base64.encodeToString(
                uid.getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE
                        | Base64.NO_WRAP
                        | Base64.NO_PADDING
        );
    }


    // =====================================
    // ACCOUNT-SPECIFIC PREFERENCES
    // =====================================

    public static SharedPreferences getPreferences(
            Context context,
            String preferenceName
    ) {

        return getPreferencesForUser(
                context,
                preferenceName,
                getCurrentUserId()
        );
    }


    public static SharedPreferences getPreferencesForUser(
            Context context,
            String preferenceName,
            String uid
    ) {

        String userPreferenceName =
                preferenceName
                        + "_user_"
                        + getStorageId(uid);

        return context.getSharedPreferences(
                userPreferenceName,
                Context.MODE_PRIVATE
        );
    }


    // =====================================
    // ACCOUNT-SPECIFIC FILE DIRECTORY
    // =====================================

    public static File getUserDirectory(Context context) {

        return getUserDirectory(
                context,
                getCurrentUserId()
        );
    }


    public static File getUserDirectory(
            Context context,
            String uid
    ) {

        File usersDirectory = new File(
                context.getFilesDir(),
                "fitx_users"
        );

        File userDirectory = new File(
                usersDirectory,
                getStorageId(uid)
        );

        if (!userDirectory.isDirectory()
                && !userDirectory.mkdirs()
                && !userDirectory.isDirectory()) {

            throw new IllegalStateException(
                    "Unable to create user storage"
            );
        }

        return userDirectory;
    }


    // =====================================
    // ACCOUNT-SPECIFIC FILE
    // =====================================

    public static File getUserFile(
            Context context,
            String fileName
    ) {

        return getUserFile(
                context,
                fileName,
                getCurrentUserId()
        );
    }


    public static File getUserFile(
            Context context,
            String fileName,
            String uid
    ) {

        if (fileName == null
                || fileName.isEmpty()
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.equals(".")
                || fileName.equals("..")) {

            throw new IllegalArgumentException(
                    "Invalid file name"
            );
        }

        return new File(
                getUserDirectory(context, uid),
                fileName
        );
    }
    // =====================================
// ACCOUNT-SPECIFIC CAMERA CACHE
// =====================================

    public static File getUserCameraDirectory(
            Context context,
            String uid) {

        File cameraRoot = new File(
                context.getCacheDir(),
                "profile_camera"
        );

        File accountDirectory = new File(
                cameraRoot,
                getStorageId(uid)
        );

        if (!accountDirectory.isDirectory()
                && !accountDirectory.mkdirs()
                && !accountDirectory.isDirectory()) {

            throw new IllegalStateException(
                    "Unable to create camera storage"
            );
        }

        return accountDirectory;
    }
    // =====================================
// DELETE ACCOUNT CAMERA CACHE
// =====================================

    static boolean deleteUserCameraCache(
            Context context,
            String uid) {

        File cameraRoot = new File(
                context.getCacheDir(),
                "profile_camera"
        );

        File accountDirectory = new File(
                cameraRoot,
                getStorageId(uid)
        );

        return deleteRecursively(accountDirectory);
    }
}