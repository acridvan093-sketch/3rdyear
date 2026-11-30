package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.nio.charset.StandardCharsets;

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
}