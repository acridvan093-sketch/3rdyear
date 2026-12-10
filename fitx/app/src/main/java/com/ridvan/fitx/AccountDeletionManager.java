package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.CancellationSignal;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class AccountDeletionManager {

    // =====================================
    // CONFIGURATION
    // =====================================

    private static final String DELETION_COLLECTION =
            "accountDeletion";

    private static final String USERS_COLLECTION =
            "users";

    private static final String LEADERBOARD_COLLECTION =
            "leaderboard";

    private static final String RECOVERY_PREFS =
            "fitx_deletion_recovery";

    private static final String CLEANUP_PREFIX =
            "cleanup_";

    private static final String CONFIRMED_PREFIX =
            "auth_deleted_";

    private static final String LOCAL_ERASED_PREFIX =
            "local_erased_";

    private static final Handler MAIN_HANDLER =
            new Handler(Looper.getMainLooper());

    private static final ExecutorService IO_EXECUTOR =
            Executors.newSingleThreadExecutor();

    private static boolean deletionRunning = false;

    private AccountDeletionManager() {
    }

    // =====================================
    // DELETION CALLBACK
    // =====================================

    public interface Callback {

        void onProgress(String message);

        void onSuccess();

        void onFailure(String message);
    }

    // =====================================
    // RECOVERY PREFERENCES
    // =====================================

    private static SharedPreferences recoveryPrefs(
            Context context) {

        return context.getApplicationContext()
                .getSharedPreferences(
                        RECOVERY_PREFS,
                        Context.MODE_PRIVATE
                );
    }

    // =====================================
    // AUTHENTICATION DELETION CONFIRMATION
    // =====================================

    private static boolean markAuthenticationDeleted(
            Context app,
            String uid) {

        return recoveryPrefs(app)

                .edit()

                .putBoolean(
                        CONFIRMED_PREFIX + uid,
                        true
                )

                .commit();
    }

    private static boolean isAuthenticationDeleted(
            Context app,
            String uid) {

        return recoveryPrefs(app)

                .getBoolean(
                        CONFIRMED_PREFIX + uid,
                        false
                );
    }

    // =====================================
    // CHECK DELETION STATUS
    // =====================================

    public static synchronized boolean isDeletionRunning() {

        return deletionRunning;
    }

    private static synchronized boolean acquireDeletion() {

        if (deletionRunning) {

            return false;
        }

        deletionRunning = true;

        return true;
    }

    private static synchronized void releaseDeletion() {

        deletionRunning = false;
    }

    // =====================================
    // CHECK ACCOUNT OWNERSHIP
    // =====================================

    private static boolean isCurrentUser(
            String uid) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        return user != null

                && uid != null

                && uid.equals(user.getUid());
    }

    // =====================================
    // CHECK PENDING DELETION
    // =====================================

    public static boolean hasPendingDeletion(
            Context context,
            String uid) {

        return AccountDeletionState.isDeleting(
                context,
                uid
        );
    }

    // =====================================
    // START VERIFIED ACCOUNT DELETION
    // =====================================

    static void deleteVerifiedAccount(
            Context context,
            String uid,
            Callback callback) {

        Context app =
                context.getApplicationContext();

        MAIN_HANDLER.post(() ->

                startDeletion(
                        app,
                        uid,
                        callback
                )
        );
    }

    // =====================================
    // PREPARE ACCOUNT DELETION
    // =====================================

    private static void startDeletion(
            Context app,
            String uid,
            Callback callback) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null

                || !user.isEmailVerified()

                || !isCurrentUser(uid)) {

            callback.onFailure(
                    "Your account session has changed."
            );

            return;
        }

        if (!NetworkUtils.hasInternet(app)) {

            callback.onFailure(
                    "Connect to the internet "
                            + "to complete account deletion."
            );

            return;
        }

        if (!acquireDeletion()) {

            callback.onFailure(
                    "Account deletion is already in progress."
            );

            return;
        }

        // Account deletion remains available
        // even during invalid device time.
        //
        // Never require valid workout time
        // to authorize account deletion.

        callback.onProgress(
                "Preparing account deletion..."
        );

        try {

            FirebaseSyncManager

                    .prepareForAccountDeletion(
                            app,
                            uid
                    )

                    .addOnCompleteListener(task -> {

                        if (!task.isSuccessful()) {

                            finishWithFailure(
                                    callback,
                                    "Unable to complete pending "
                                            + "synchronization. "
                                            + "Reconnect and retry deletion."
                            );

                            return;
                        }

                        if (!isCurrentUser(uid)) {

                            finishWithFailure(
                                    callback,
                                    "Your account session has changed."
                            );

                            return;
                        }

                        // Prevent new account-specific
                        // storage operations.

                        if (!AccountDeletionState.isDeleting(
                                app,
                                uid
                        )) {

                            if (!AccountDeletionState.beginDeletion(
                                    app,
                                    uid
                            )) {

                                finishWithFailure(
                                        callback,
                                        "Unable to save account deletion state."
                                );

                                return;
                            }
                        }

                        stopAccountActivity(
                                app,
                                uid,
                                callback
                        );
                    });

        } catch (RuntimeException exception) {

            finishWithFailure(
                    callback,
                    "Unable to prepare account deletion. "
                            + "Please retry."
            );
        }
    }

    // =====================================
    // WAIT FOR ACCOUNT STORAGE OPERATIONS
    // =====================================

    private static void awaitAccountStorageIdle() {

        // ACTIVITY DATA

        ActivityStepTracker.awaitStorageIdle();

        WorkoutMetrics.awaitStorageIdle();

        ProfileActivity.awaitPhotoStorageIdle();

        // DAILY QUEST DATA

        DailyQuestProgress.awaitStorageIdle();

        MaintenanceProgress.awaitStorageIdle();

        WorkoutPlanManager.awaitStorageIdle();

        // FREESTYLE PERSONAL BESTS

        FreestyleRecords.awaitStorageIdle();

        // TROPHY REWARDS

        TrophyManager.awaitStorageIdle();

        // WORKOUT SCHEDULES AND REMINDERS

        DailyGoalsPreferences.awaitStorageIdle();

        // PERSISTENT DEVICE TIME SECURITY

        TimeSecurityManager.awaitStorageIdle();

        // LEADERBOARD SYNCHRONIZATION

        FirebaseLeaderboardManager.awaitStorageIdle();

        // NOTIFICATION HISTORY

        synchronized (FitXNotificationStore.class) {

            // Wait for synchronized notification
            // storage operations to finish.
        }

        // Each storage barrier is acquired
        // independently. No group of class
        // locks is held simultaneously here.
    }

    // =====================================
    // STOP BACKGROUND ACCOUNT ACTIVITY
    // =====================================

    private static void stopAccountActivity(
            Context app,
            String uid,
            Callback callback) {

        if (!isCurrentUser(uid)) {

            finishWithFailure(
                    callback,
                    "Your account session has changed."
            );

            return;
        }

        StepTrackingManager.stop(app);

        callback.onProgress(
                "Stopping account activity..."
        );

        DailyReminderScheduler.onUserLogout(app);

        ActivityCaloriesManager.resetForAccountChange();

        FirebaseSyncManager.shutdown();

        // Wait for storage operations outside
        // the main application thread.

        IO_EXECUTOR.execute(() -> {

            try {

                awaitAccountStorageIdle();

                MAIN_HANDLER.post(() -> {

                    if (!isCurrentUser(uid)) {

                        finishWithFailure(
                                callback,
                                "Your account session has changed."
                        );

                        return;
                    }

                    checkOnlineDeletionState(
                            app,
                            uid,
                            callback
                    );
                });

            } catch (Exception exception) {

                MAIN_HANDLER.post(() ->

                        finishWithFailure(
                                callback,
                                "Unable to prepare local data "
                                        + "for deletion."
                        )
                );
            }
        });
    }

    // =====================================
    // CHECK EXISTING SERVER DELETION MARKER
    // =====================================

    private static void checkOnlineDeletionState(
            Context app,
            String uid,
            Callback callback) {

        callback.onProgress(
                "Checking online account data..."
        );

        FirebaseFirestore firestore =
                FirebaseFirestore.getInstance();

        firestore.collection(DELETION_COLLECTION)

                .document(uid)

                .get(Source.SERVER)

                .addOnCompleteListener(task -> {

                    if (!task.isSuccessful()) {

                        finishWithFailure(
                                callback,
                                "Unable to verify online deletion "
                                        + "status. Check your connection."
                        );

                        return;
                    }

                    if (!isCurrentUser(uid)) {

                        finishWithFailure(
                                callback,
                                "Your account session has changed."
                        );

                        return;
                    }

                    if (task.getResult() != null

                            && task.getResult().exists()) {

                        // Resume an earlier deletion.

                        prepareAuthenticationDeletion(
                                app,
                                uid,
                                callback
                        );

                    } else {

                        deleteOnlineData(
                                app,
                                uid,
                                callback
                        );
                    }
                });
    }

    // =====================================
    // DELETE ONLINE ACCOUNT DATA
    // =====================================

    private static void deleteOnlineData(
            Context app,
            String uid,
            Callback callback) {

        if (!isCurrentUser(uid)) {

            finishWithFailure(
                    callback,
                    "Your account session has changed."
            );

            return;
        }

        callback.onProgress(
                "Removing online profile and rankings..."
        );

        FirebaseFirestore firestore =
                FirebaseFirestore.getInstance();

        DocumentReference profileReference =
                firestore.collection(USERS_COLLECTION)

                        .document(uid);

        DocumentReference leaderboardReference =
                firestore.collection(LEADERBOARD_COLLECTION)

                        .document(uid);

        DocumentReference deletionReference =
                firestore.collection(DELETION_COLLECTION)

                        .document(uid);

        Map<String, Object> deletionMarker =
                new HashMap<>();

        deletionMarker.put(
                "deletedAt",
                FieldValue.serverTimestamp()
        );

        WriteBatch batch =
                firestore.batch();

        batch.delete(profileReference);

        batch.delete(leaderboardReference);

        batch.set(
                deletionReference,
                deletionMarker
        );

        // Atomically delete the public profile
        // and leaderboard entry while saving
        // the server-side deletion marker.

        batch.commit()

                .addOnCompleteListener(task -> {

                    if (!task.isSuccessful()) {

                        finishWithFailure(
                                callback,
                                "Unable to remove online account "
                                        + "data. Please retry."
                        );

                        return;
                    }

                    if (!isCurrentUser(uid)) {

                        finishWithFailure(
                                callback,
                                "Online data was removed, but "
                                        + "the account session changed."
                        );

                        return;
                    }

                    prepareAuthenticationDeletion(
                            app,
                            uid,
                            callback
                    );
                });
    }

    // =====================================
    // LOCAL CLEANUP RECOVERY MARKER
    // =====================================

    private static boolean saveCleanupMarker(
            Context app,
            String uid) {

        return recoveryPrefs(app)

                .edit()

                .putBoolean(
                        CLEANUP_PREFIX + uid,
                        true
                )

                .commit();
    }

    private static boolean clearCleanupMarker(
            Context app,
            String uid) {

        return recoveryPrefs(app)

                .edit()

                .remove(CLEANUP_PREFIX + uid)

                .remove(CONFIRMED_PREFIX + uid)

                .remove(LOCAL_ERASED_PREFIX + uid)

                .commit();
    }

    // =====================================
    // LOCAL ERASURE CONFIRMATION
    // =====================================

    private static boolean markLocalDataErased(
            Context app,
            String uid) {

        return recoveryPrefs(app)

                .edit()

                .putBoolean(
                        LOCAL_ERASED_PREFIX + uid,
                        true
                )

                .commit();
    }

    private static boolean isLocalDataErased(
            Context app,
            String uid) {

        return recoveryPrefs(app)

                .getBoolean(
                        LOCAL_ERASED_PREFIX + uid,
                        false
                );
    }

    // =====================================
    // PREPARE AUTHENTICATION DELETION
    // =====================================

    private static void prepareAuthenticationDeletion(
            Context app,
            String uid,
            Callback callback) {

        if (!isCurrentUser(uid)) {

            finishWithFailure(
                    callback,
                    "Your account session has changed."
            );

            return;
        }

        if (!saveCleanupMarker(app, uid)) {

            finishWithFailure(
                    callback,
                    "Unable to save recovery information."
            );

            return;
        }

        callback.onProgress(
                "Removing locally stored information..."
        );

        IO_EXECUTOR.execute(() -> {

            boolean success;

            try {

                success = eraseLocalAccountData(
                        app,
                        uid
                );

                if (success) {

                    success = markLocalDataErased(
                            app,
                            uid
                    );
                }

            } catch (Exception exception) {

                success = false;
            }

            final boolean localDataRemoved =
                    success;

            MAIN_HANDLER.post(() -> {

                if (!localDataRemoved) {

                    finishWithFailure(
                            callback,
                            "Local cleanup is incomplete. "
                                    + "Please retry."
                    );

                    return;
                }

                if (!isCurrentUser(uid)) {

                    finishWithFailure(
                            callback,
                            "Your account session has changed."
                    );

                    return;
                }

                deleteAuthenticationAccount(
                        app,
                        uid,
                        callback
                );
            });
        });
    }

    // =====================================
    // DELETE FIREBASE AUTHENTICATION ACCOUNT
    // =====================================

    private static void deleteAuthenticationAccount(
            Context app,
            String uid,
            Callback callback) {

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user == null

                || !uid.equals(user.getUid())) {

            finishWithFailure(
                    callback,
                    "Your account session has changed."
            );

            return;
        }

        // Require successful local cleanup
        // before deleting authentication.

        if (!isLocalDataErased(
                app,
                uid
        )) {

            finishWithFailure(
                    callback,
                    "Local cleanup has not been confirmed. "
                            + "Please retry."
            );

            return;
        }

        callback.onProgress(
                "Removing your FitX account..."
        );

        user.delete()

                .addOnCompleteListener(task -> {

                    if (!task.isSuccessful()) {

                        if (task.getException() instanceof
                                FirebaseAuthRecentLoginRequiredException) {

                            finishWithFailure(
                                    callback,
                                    "Please verify your identity "
                                            + "again to finish deletion."
                            );

                        } else {

                            finishWithFailure(
                                    callback,
                                    "Account removal is incomplete. "
                                            + "Please reconnect and retry."
                            );
                        }

                        return;
                    }

                    // Firebase has acknowledged
                    // authentication deletion.

                    if (!markAuthenticationDeleted(
                            app,
                            uid
                    )) {

                        finishWithFailure(
                                callback,
                                "Your online account was removed, "
                                        + "but recovery information "
                                        + "could not be saved."
                        );

                        return;
                    }

                    removeLocalData(
                            app,
                            uid,
                            callback
                    );
                });
    }

    // =====================================
    // REMOVE REMAINING LOCAL ACCOUNT DATA
    // =====================================

    private static void removeLocalData(
            Context app,
            String uid,
            Callback callback) {

        callback.onProgress(
                "Removing locally stored information..."
        );

        IO_EXECUTOR.execute(() -> {

            boolean success = false;

            try {

                success = performLocalCleanup(
                        app,
                        uid
                );

            } catch (Exception ignored) {

                // Preserve recovery information
                // for the next cleanup attempt.
            }

            final boolean cleanupSuccessful =
                    success;

            MAIN_HANDLER.post(() -> {

                if (!cleanupSuccessful) {

                    finishWithFailure(
                            callback,
                            "Your online account was removed, "
                                    + "but local cleanup is incomplete."
                    );

                    return;
                }

                finishWithSuccess(
                        app,
                        uid,
                        callback
                );
            });
        });
    }

    // =====================================
    // ERASE ACCOUNT-SPECIFIC LOCAL DATA
    // =====================================

    private static boolean eraseLocalAccountData(
            Context app,
            String uid) {

        if (uid == null || uid.isEmpty()) {

            return false;
        }

        // An authenticated account must have
        // an active deletion marker before
        // its local information is removed.

        if (isCurrentUser(uid)

                && !AccountDeletionState.isDeleting(
                app,
                uid
        )) {

            return false;
        }

        // Ensure existing storage operations
        // have completed before erasure.

        awaitAccountStorageIdle();

        boolean storageDeleted;

        synchronized (FitXNotificationStore.class) {

            // UserStorage handles UID-specific
            // preference and file removal.
            //
            // This includes:
            //
            // - Daily Quest completion history
            // - Lifetime XP and levels
            // - Workout progression
            // - Maintenance Mode progress
            // - Freestyle personal-best records
            // - Daily and weekly trophy records
            // - Active workout schedules
            // - Pending workout schedules
            // - Reminder preferences
            // - Persistent time-security records
            // - Leaderboard synchronization state
            // - Account profile information
            // - Activity and workout metrics
            // - Account-specific notification history

            storageDeleted =
                    UserStorage.deleteUserData(
                            app,
                            uid
                    );
        }

        // Remove account-specific email
        // verification cooldown information.

        boolean verificationDeleted =
                app.getSharedPreferences(
                                "fitx_email_verification",
                                Context.MODE_PRIVATE
                        )

                        .edit()

                        .remove("cooldown_" + uid)

                        .commit();

        boolean cameraFilesDeleted =
                deleteTemporaryCameraFiles(
                        app,
                        uid
                );

        return storageDeleted

                && verificationDeleted

                && cameraFilesDeleted;
    }

    // =====================================
    // COMPLETE CONFIRMED LOCAL CLEANUP
    // =====================================

    private static boolean performLocalCleanup(
            Context app,
            String uid) {

        if (!isAuthenticationDeleted(
                app,
                uid
        )) {

            return false;
        }

        // Repeat local cleanup after confirmed
        // authentication deletion.

        if (!eraseLocalAccountData(
                app,
                uid
        )) {

            return false;
        }

        if (!AccountDeletionState.clearDeletionState(
                app,
                uid
        )) {

            return false;
        }

        return clearCleanupMarker(
                app,
                uid
        );
    }

    // =====================================
    // COMPLETE ACCOUNT DELETION
    // =====================================

    private static void finishWithSuccess(
            Context app,
            String uid,
            Callback callback) {

        FirebaseUser currentUser =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        // Never sign out a different account.

        if (currentUser != null

                && !uid.equals(currentUser.getUid())) {

            releaseDeletion();

            callback.onSuccess();

            return;
        }

        if (currentUser != null) {

            FirebaseAuth.getInstance().signOut();
        }

        callback.onProgress(
                "Clearing authentication session..."
        );

        clearCredentialSession(
                app,
                () -> {

                    releaseDeletion();

                    callback.onSuccess();
                }
        );
    }

    // =====================================
    // HANDLE INCOMPLETE DELETION
    // =====================================

    private static void finishWithFailure(
            Callback callback,
            String message) {

        releaseDeletion();

        // Preserve deletion and recovery markers.
        //
        // Do not restart background synchronization
        // for an account pending deletion.

        callback.onFailure(message);
    }

    // =====================================
    // FIND PENDING CONFIRMED LOCAL CLEANUP
    // =====================================

    public static List<String> getPendingLocalCleanup(
            Context context) {

        Context app =
                context.getApplicationContext();

        SharedPreferences preferences =
                recoveryPrefs(app);

        List<String> pendingUsers =
                new ArrayList<>();

        for (String key :
                preferences.getAll().keySet()) {

            if (!key.startsWith(CLEANUP_PREFIX)) {

                continue;
            }

            String uid =
                    key.substring(
                            CLEANUP_PREFIX.length()
                    );

            if (uid.isEmpty()) {

                continue;
            }

            if (preferences.getBoolean(
                    key,
                    false
            )

                    && isAuthenticationDeleted(
                    app,
                    uid
            )) {

                pendingUsers.add(uid);
            }
        }

        return pendingUsers;
    }

    // =====================================
    // CHECK LOCAL RECOVERY REQUIREMENT
    // =====================================

    public static boolean needsLocalRecovery(
            Context context) {

        return !getPendingLocalCleanup(context)
                .isEmpty();
    }

    // =====================================
    // RECOVER CONFIRMED LOCAL DELETIONS
    // =====================================

    public static void recoverPendingLocalData(
            Context context,
            Callback callback) {

        Context app =
                context.getApplicationContext();

        MAIN_HANDLER.post(() -> {

            if (!acquireDeletion()) {

                callback.onFailure(
                        "Another deletion operation "
                                + "is already running."
                );

                return;
            }

            List<String> pendingUsers =
                    getPendingLocalCleanup(app);

            if (pendingUsers.isEmpty()) {

                releaseDeletion();

                callback.onSuccess();

                return;
            }

            callback.onProgress(
                    "Finishing pending local cleanup..."
            );

            IO_EXECUTOR.execute(() -> {

                boolean success = true;

                for (String uid : pendingUsers) {

                    try {

                        // Do not erase data belonging
                        // to an authenticated user.

                        if (isCurrentUser(uid)) {

                            success = false;

                            continue;
                        }

                        if (!performLocalCleanup(
                                app,
                                uid
                        )) {

                            success = false;
                        }

                    } catch (Exception exception) {

                        success = false;
                    }
                }

                final boolean recovered =
                        success;

                MAIN_HANDLER.post(() -> {

                    releaseDeletion();

                    if (recovered) {

                        callback.onSuccess();

                    } else {

                        callback.onFailure(
                                "Some local information "
                                        + "could not be removed. "
                                        + "Please retry."
                        );
                    }
                });
            });
        });
    }

    // =====================================
    // CHECK SERVER-SIDE DELETION STATE
    // =====================================

    public static Task<Boolean> checkServerDeletionState(
            Context context,
            String uid) {

        Context app =
                context.getApplicationContext();

        if (!isCurrentUser(uid)) {

            return Tasks.forException(
                    new IllegalStateException(
                            "Account session has changed"
                    )
            );
        }

        return FirebaseFirestore.getInstance()

                .collection(DELETION_COLLECTION)

                .document(uid)

                .get(Source.SERVER)

                .continueWithTask(task -> {

                    if (!task.isSuccessful()) {

                        Exception error =
                                task.getException();

                        return Tasks.<Boolean>forException(

                                error != null

                                        ? error

                                        : new IllegalStateException(
                                        "Unable to check deletion status"
                                )
                        );
                    }

                    if (!isCurrentUser(uid)) {

                        return Tasks.<Boolean>forException(
                                new IllegalStateException(
                                        "Account session has changed"
                                )
                        );
                    }

                    boolean deleting =

                            task.getResult() != null

                                    && task.getResult().exists();

                    if (deleting) {

                        if (!AccountDeletionState.beginDeletion(
                                app,
                                uid
                        )) {

                            return Tasks.<Boolean>forException(
                                    new IllegalStateException(
                                            "Unable to save deletion state"
                                    )
                            );
                        }
                    }

                    return Tasks.forResult(deleting);
                });
    }

    // =====================================
    // REMOVE TEMPORARY CAMERA FILES
    // =====================================

    private static boolean deleteTemporaryCameraFiles(
            Context app,
            String uid) {

        return UserStorage.deleteUserCameraCache(
                app,
                uid
        );
    }

    // =====================================
    // CLEAR CREDENTIAL MANAGER SESSION
    // =====================================

    private static void clearCredentialSession(
            Context app,
            Runnable onComplete) {

        AtomicBoolean completed =
                new AtomicBoolean(false);

        Runnable finish = () -> {

            if (completed.compareAndSet(
                    false,
                    true
            )) {

                MAIN_HANDLER.post(onComplete);
            }
        };

        CancellationSignal cancellation =
                new CancellationSignal();

        // Prevent credential cleanup from
        // indefinitely blocking completion.

        MAIN_HANDLER.postDelayed(() -> {

            if (!completed.get()) {

                cancellation.cancel();

                finish.run();
            }

        }, 5000L);

        try {

            CredentialManager credentialManager =
                    CredentialManager.create(app);

            credentialManager.clearCredentialStateAsync(

                    new ClearCredentialStateRequest(),

                    cancellation,

                    ContextCompat.getMainExecutor(app),

                    new CredentialManagerCallback<
                            Void,
                            ClearCredentialException>() {

                        @Override
                        public void onResult(
                                Void result) {

                            finish.run();
                        }

                        @Override
                        public void onError(
                                @NonNull
                                ClearCredentialException error) {

                            finish.run();
                        }
                    }
            );

        } catch (Exception exception) {

            finish.run();
        }
    }
}