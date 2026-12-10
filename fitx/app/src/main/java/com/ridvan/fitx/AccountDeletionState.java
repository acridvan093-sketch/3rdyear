package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public final class AccountDeletionState {

    private static final String PREFS_NAME =
            "fitx_account_deletion_state";

    private static final String KEY_PREFIX =
            "deleting_";

    private AccountDeletionState() {
    }

    // =====================================
    // DELETION STATE STORAGE
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return context.getApplicationContext()
                .getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                );
    }

    // =====================================
    // CHECK WHETHER DELETION IS ACTIVE
    // =====================================

    public static synchronized boolean isDeleting(
            Context context,
            String uid) {

        if (uid == null || uid.isEmpty()) {
            return false;
        }

        return prefs(context).getBoolean(
                KEY_PREFIX + uid,
                false
        );
    }

    // =====================================
    // MARK ACCOUNT FOR DELETION
    // =====================================

    static synchronized boolean beginDeletion(
            Context context,
            String uid) {

        if (uid == null || uid.isEmpty()) {
            return false;
        }

        return prefs(context)
                .edit()
                .putBoolean(
                        KEY_PREFIX + uid,
                        true
                )
                .commit();
    }

    // =====================================
    // REMOVE DELETION STATE
    // =====================================

    static synchronized boolean clearDeletionState(
            Context context,
            String uid) {

        if (uid == null || uid.isEmpty()) {
            return false;
        }

        return prefs(context)
                .edit()
                .remove(KEY_PREFIX + uid)
                .commit();
    }
    // =====================================
// CHECK WHETHER AN ACCOUNT IS ACTIVE
// =====================================

    public static boolean isAccountActive(
            Context context,
            String uid) {

        if (uid == null || uid.isEmpty()) {
            return false;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && uid.equals(user.getUid())
                && !isDeleting(context, uid);
    }


// =====================================
// CHECK CURRENT ACCOUNT
// =====================================

    public static boolean isCurrentAccountActive(
            Context context) {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && isAccountActive(
                context,
                user.getUid()
        );
    }
}