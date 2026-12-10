package com.ridvan.fitx;

import android.app.Activity;
import android.os.CancellationSignal;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;

public final class AccountReauthenticationManager {

    private AccountReauthenticationManager() {
    }

    // =====================================
    // REAUTHENTICATION CALLBACK
    // =====================================

    public interface Callback {

        void onSuccess(String uid);

        void onFailure(String message);

        void onCancelled();
    }

    // =====================================
    // GET CURRENT FIREBASE USER
    // =====================================

    private static FirebaseUser getCurrentUser() {

        return FirebaseAuth.getInstance()
                .getCurrentUser();
    }

    // =====================================
    // VALIDATE ACCOUNT OWNERSHIP
    // =====================================

    private static boolean isCurrentUser(
            String uid) {

        FirebaseUser user = getCurrentUser();

        return user != null
                && uid != null
                && uid.equals(user.getUid());
    }

    // =====================================
    // CHECK ACTIVITY AVAILABILITY
    // =====================================

    private static boolean isActivityAvailable(
            Activity activity) {

        return activity != null
                && !activity.isFinishing()
                && !activity.isDestroyed();
    }

    // =====================================
    // CHECK LINKED AUTHENTICATION PROVIDER
    // =====================================

    private static boolean hasProvider(
            FirebaseUser user,
            String providerId) {

        if (user == null) {
            return false;
        }

        for (UserInfo info : user.getProviderData()) {

            if (providerId.equals(
                    info.getProviderId()
            )) {

                return true;
            }
        }

        return false;
    }

    // =====================================
    // CHECK PASSWORD AUTHENTICATION SUPPORT
    // =====================================

    public static boolean supportsPassword() {

        return hasProvider(
                getCurrentUser(),
                EmailAuthProvider.PROVIDER_ID
        );
    }

    // =====================================
    // CHECK GOOGLE AUTHENTICATION SUPPORT
    // =====================================

    public static boolean supportsGoogle() {

        return hasProvider(
                getCurrentUser(),
                GoogleAuthProvider.PROVIDER_ID
        );
    }

    // =====================================
    // EMAIL AND PASSWORD REAUTHENTICATION
    // =====================================

    public static void reauthenticateWithPassword(
            Activity activity,
            String expectedUid,
            String password,
            Callback callback) {

        if (!isActivityAvailable(activity)) {
            return;
        }

        FirebaseUser user = getCurrentUser();

        if (user == null
                || !isCurrentUser(expectedUid)) {

            callback.onFailure(
                    "Your account session has changed."
            );

            return;
        }

        if (!hasProvider(
                user,
                EmailAuthProvider.PROVIDER_ID
        )) {

            callback.onFailure(
                    "Password authentication is not available "
                            + "for this account."
            );

            return;
        }

        String email = user.getEmail();

        if (email == null || email.isEmpty()) {

            callback.onFailure(
                    "Unable to identify your account email."
            );

            return;
        }

        if (password == null || password.isEmpty()) {

            callback.onFailure(
                    "Please enter your password."
            );

            return;
        }

        try {

            AuthCredential credential =
                    EmailAuthProvider.getCredential(
                            email,
                            password
                    );

            performReauthentication(
                    activity,
                    user,
                    expectedUid,
                    credential,
                    null,
                    callback
            );

        } catch (Exception exception) {

            callback.onFailure(
                    getErrorMessage(exception)
            );
        }
    }

    // =====================================
    // GOOGLE ACCOUNT REAUTHENTICATION
    // =====================================

    public static CancellationSignal reauthenticateWithGoogle(
            Activity activity,
            String expectedUid,
            Callback callback) {

        CancellationSignal cancellationSignal =
                new CancellationSignal();

        if (!isActivityAvailable(activity)) {
            return cancellationSignal;
        }

        FirebaseUser user = getCurrentUser();

        if (user == null
                || !isCurrentUser(expectedUid)) {

            callback.onFailure(
                    "Your account session has changed."
            );

            return cancellationSignal;
        }

        if (!hasProvider(
                user,
                GoogleAuthProvider.PROVIDER_ID
        )) {

            callback.onFailure(
                    "Google authentication is not available "
                            + "for this account."
            );

            return cancellationSignal;
        }

        try {

            CredentialManager credentialManager =
                    CredentialManager.create(activity);

            // Reuse the existing Firebase OAuth client ID.

            GetSignInWithGoogleOption googleOption =
                    new GetSignInWithGoogleOption.Builder(
                            activity.getString(
                                    R.string.default_web_client_id
                            )
                    ).build();

            GetCredentialRequest request =
                    new GetCredentialRequest.Builder()
                            .addCredentialOption(googleOption)
                            .build();

            credentialManager.getCredentialAsync(

                    activity,

                    request,

                    cancellationSignal,

                    ContextCompat.getMainExecutor(activity),

                    new CredentialManagerCallback<
                            GetCredentialResponse,
                            GetCredentialException>() {

                        @Override
                        public void onResult(
                                @NonNull GetCredentialResponse result) {

                            if (!isActivityAvailable(activity)) {
                                return;
                            }

                            if (cancellationSignal.isCanceled()) {

                                callback.onCancelled();

                                return;
                            }

                            if (!isCurrentUser(expectedUid)) {

                                callback.onFailure(
                                        "Your account session "
                                                + "has changed."
                                );

                                return;
                            }

                            handleGoogleCredential(
                                    activity,
                                    user,
                                    expectedUid,
                                    result,
                                    cancellationSignal,
                                    callback
                            );
                        }

                        @Override
                        public void onError(
                                @NonNull GetCredentialException error) {

                            if (!isActivityAvailable(activity)) {
                                return;
                            }

                            if (cancellationSignal.isCanceled()
                                    || error instanceof
                                    GetCredentialCancellationException) {

                                callback.onCancelled();

                                return;
                            }

                            callback.onFailure(
                                    "Google verification failed. "
                                            + "Please try again."
                            );
                        }
                    }
            );

        } catch (Exception exception) {

            callback.onFailure(
                    getErrorMessage(exception)
            );
        }

        return cancellationSignal;
    }

    // =====================================
    // PROCESS GOOGLE CREDENTIAL
    // =====================================

    private static void handleGoogleCredential(
            Activity activity,
            FirebaseUser user,
            String expectedUid,
            GetCredentialResponse response,
            CancellationSignal cancellationSignal,
            Callback callback) {

        Credential credential =
                response.getCredential();

        if (!(credential instanceof CustomCredential)) {

            callback.onFailure(
                    "Unsupported Google credential."
            );

            return;
        }

        CustomCredential customCredential =
                (CustomCredential) credential;

        if (!GoogleIdTokenCredential
                .TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                .equals(customCredential.getType())) {

            callback.onFailure(
                    "Invalid Google credential type."
            );

            return;
        }

        try {

            GoogleIdTokenCredential googleCredential =
                    GoogleIdTokenCredential.createFrom(
                            customCredential.getData()
                    );

            String idToken =
                    googleCredential.getIdToken();

            if (idToken == null || idToken.isEmpty()) {

                callback.onFailure(
                        "Unable to verify your Google account."
                );

                return;
            }

            AuthCredential firebaseCredential =
                    GoogleAuthProvider.getCredential(
                            idToken,
                            null
                    );

            // Firebase verifies that the credential
            // belongs to the original account.

            performReauthentication(
                    activity,
                    user,
                    expectedUid,
                    firebaseCredential,
                    cancellationSignal,
                    callback
            );

        } catch (Exception exception) {

            callback.onFailure(
                    "Unable to process Google verification. "
                            + "Please try again."
            );
        }
    }

    // =====================================
    // PERFORM FIREBASE REAUTHENTICATION
    // =====================================

    private static void performReauthentication(
            Activity activity,
            FirebaseUser user,
            String expectedUid,
            AuthCredential credential,
            CancellationSignal cancellationSignal,
            Callback callback) {

        if (!isActivityAvailable(activity)) {
            return;
        }

        if (cancellationSignal != null
                && cancellationSignal.isCanceled()) {

            callback.onCancelled();

            return;
        }

        if (!isCurrentUser(expectedUid)
                || !expectedUid.equals(user.getUid())) {

            callback.onFailure(
                    "Your account session has changed."
            );

            return;
        }

        // IMPORTANT:
        // Reauthenticate the existing user.
        // Do not sign in as a different user.

        user.reauthenticate(credential)

                .addOnCompleteListener(
                        ContextCompat.getMainExecutor(activity),
                        task -> {

                            if (!isActivityAvailable(activity)) {
                                return;
                            }

                            if (cancellationSignal != null
                                    && cancellationSignal.isCanceled()) {

                                callback.onCancelled();

                                return;
                            }

                            if (!isCurrentUser(expectedUid)) {

                                callback.onFailure(
                                        "Your account session "
                                                + "has changed."
                                );

                                return;
                            }

                            if (!task.isSuccessful()) {

                                callback.onFailure(
                                        getErrorMessage(
                                                task.getException()
                                        )
                                );

                                return;
                            }

                            // Obtain a refreshed Firebase token
                            // before performing sensitive operations.

                            refreshAuthenticationToken(
                                    activity,
                                    user,
                                    expectedUid,
                                    cancellationSignal,
                                    callback
                            );
                        }
                );
    }

    // =====================================
    // REFRESH FIREBASE AUTHENTICATION TOKEN
    // =====================================

    private static void refreshAuthenticationToken(
            Activity activity,
            FirebaseUser user,
            String expectedUid,
            CancellationSignal cancellationSignal,
            Callback callback) {

        user.getIdToken(true)

                .addOnCompleteListener(
                        ContextCompat.getMainExecutor(activity),
                        task -> {

                            if (!isActivityAvailable(activity)) {
                                return;
                            }

                            if (cancellationSignal != null
                                    && cancellationSignal.isCanceled()) {

                                callback.onCancelled();

                                return;
                            }

                            if (!isCurrentUser(expectedUid)) {

                                callback.onFailure(
                                        "Your account session "
                                                + "has changed."
                                );

                                return;
                            }

                            if (!task.isSuccessful()) {

                                callback.onFailure(
                                        getErrorMessage(
                                                task.getException()
                                        )
                                );

                                return;
                            }

                            callback.onSuccess(expectedUid);
                        }
                );
    }

    // =====================================
    // USER-FRIENDLY ERROR MESSAGES
    // =====================================

    private static String getErrorMessage(
            Exception exception) {

        if (exception instanceof FirebaseNetworkException) {

            return "Check your internet connection "
                    + "and try again.";
        }

        if (exception instanceof
                FirebaseTooManyRequestsException) {

            return "Too many verification attempts. "
                    + "Please try again later.";
        }

        if (exception instanceof
                FirebaseAuthInvalidUserException) {

            return "This account is no longer available.";
        }

        if (exception instanceof FirebaseAuthException) {

            String errorCode =
                    ((FirebaseAuthException) exception)
                            .getErrorCode();

            if ("ERROR_USER_MISMATCH".equals(errorCode)) {

                return "Please authenticate using the "
                        + "Google account associated with FitX.";
            }

            if ("ERROR_WRONG_PASSWORD".equals(errorCode)
                    || "ERROR_INVALID_CREDENTIAL".equals(errorCode)
                    || "ERROR_INVALID_LOGIN_CREDENTIALS".equals(errorCode)) {

                return "Incorrect or invalid authentication "
                        + "credentials. Please try again.";
            }

            if ("ERROR_USER_DISABLED".equals(errorCode)) {

                return "This account has been disabled.";
            }
        }

        if (exception instanceof
                FirebaseAuthInvalidCredentialsException) {

            return "Unable to verify your credentials. "
                    + "Please try again.";
        }

        return "Identity verification failed. "
                + "Please try again.";
    }
}