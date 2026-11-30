package com.ridvan.fitx;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import androidx.credentials.CredentialManager;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;

public class VerifyEmailActivity extends AppCompatActivity {

    // =====================================
    // CONSTANTS
    // =====================================

    public static final String EXTRA_NEW_ACCOUNT =
            "new_account";

    private static final long RESEND_COOLDOWN =
            60000L;

    private static final int COLOR_GREEN =
            Color.parseColor("#53ED8D");

    private static final int COLOR_GRAY =
            Color.parseColor("#92999D");

    private static final int COLOR_RED =
            Color.parseColor("#FF7777");

    // =====================================
    // FIREBASE
    // =====================================

    private FirebaseAuth firebaseAuth;

    private SharedPreferences verificationPreferences;

    // =====================================
    // UI
    // =====================================

    private TextView verificationEmailText;
    private TextView verificationStatus;
    private TextView verificationLogout;

    private Button checkVerificationButton;
    private Button resendVerificationButton;

    private ProgressBar verificationProgress;

    // =====================================
    // STATE
    // =====================================

    private CountDownTimer resendTimer;

    private boolean isLoading = false;
    private boolean navigating = false;
    private boolean firstResume = true;

    private long cooldownUntil = 0L;

    private String userUid;
    private void signOutCurrentAccount() {

        DailyReminderScheduler.onUserLogout(this);

        ActivityCaloriesManager.resetForAccountChange();

        firebaseAuth.signOut();
    }


    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_verify_email);

        setupWindowInsets();

        firebaseAuth = FirebaseAuth.getInstance();

        verificationPreferences = getSharedPreferences(
                "fitx_email_verification",
                MODE_PRIVATE
        );

        initializeViews();

        setupListeners();

        FirebaseUser user = firebaseAuth.getCurrentUser();

        if (user == null) {

            openAuthentication();

            return;
        }

        userUid = user.getUid();

        if (user.isEmailVerified()) {

            openHome();

            return;
        }

        verificationEmailText.setText(user.getEmail());

        restoreCooldown();

        boolean newAccount = getIntent().getBooleanExtra(
                EXTRA_NEW_ACCOUNT,
                false
        );

        // Consume the flag so that reopening or rotating
        // the activity does not automatically send again.

        getIntent().removeExtra(EXTRA_NEW_ACCOUNT);

        if (newAccount && savedInstanceState == null) {

            sendVerificationEmail();
        }
    }


    // =====================================
    // INITIALIZE VIEWS
    // =====================================

    private void initializeViews() {

        verificationEmailText =
                findViewById(R.id.verificationEmailText);

        verificationStatus =
                findViewById(R.id.verificationStatus);

        verificationLogout =
                findViewById(R.id.verificationLogout);

        checkVerificationButton =
                findViewById(R.id.checkVerificationButton);

        resendVerificationButton =
                findViewById(R.id.resendVerificationButton);

        verificationProgress =
                findViewById(R.id.verificationProgress);
    }


    // =====================================
    // CLICK LISTENERS
    // =====================================

    private void setupListeners() {

        checkVerificationButton.setOnClickListener(
                v -> checkEmailVerification(true)
        );

        resendVerificationButton.setOnClickListener(
                v -> sendVerificationEmail()
        );

        verificationLogout.setOnClickListener(
                v -> confirmLogout()
        );
    }


    // =====================================
    // AUTOMATIC VERIFICATION CHECK
    // =====================================

    @Override
    protected void onResume() {

        super.onResume();

        if (navigating) {
            return;
        }

        if (firstResume) {

            firstResume = false;

            if (!isLoading) {
                checkEmailVerification(false);
            }

            return;
        }

        if (!isLoading) {

            checkEmailVerification(false);
        }
    }


    // =====================================
    // SEND VERIFICATION EMAIL
    // =====================================

    private void sendVerificationEmail() {

        if (isLoading || navigating) {
            return;
        }

        if (System.currentTimeMillis() < cooldownUntil) {
            return;
        }

        FirebaseUser user = firebaseAuth.getCurrentUser();

        if (user == null) {

            openAuthentication();

            return;
        }

        if (!user.getUid().equals(userUid)) {

            openAuthentication();

            return;
        }

        setLoading(true);

        // Save the cooldown before sending to prevent
        // repeated requests after activity recreation.

        saveCooldown();

        startResendTimer();

        setStatus(
                "Sending verification email...",
                COLOR_GRAY
        );

        user.sendEmailVerification()
                .addOnCompleteListener(task -> {

                    if (!canUpdateScreen()) {
                        return;
                    }

                    setLoading(false);

                    if (task.isSuccessful()) {

                        setStatus(
                                "Verification email sent",
                                COLOR_GREEN
                        );

                        showMessage(
                                "Check your email inbox"
                        );

                    } else {

                        if (task.getException()
                                instanceof FirebaseNetworkException) {

                            setStatus(
                                    "Check your internet connection",
                                    COLOR_RED
                            );

                        } else if (task.getException()
                                instanceof FirebaseTooManyRequestsException) {

                            setStatus(
                                    "Too many requests. Try again later.",
                                    COLOR_RED
                            );

                        } else {

                            setStatus(
                                    "Unable to send verification email",
                                    COLOR_RED
                            );
                        }
                    }
                });
    }


    // =====================================
    // CHECK EMAIL VERIFICATION
    // =====================================

    private void checkEmailVerification(
            boolean showFeedback
    ) {

        if (isLoading || navigating) {
            return;
        }

        FirebaseUser user = firebaseAuth.getCurrentUser();

        if (user == null) {

            openAuthentication();

            return;
        }

        if (!user.getUid().equals(userUid)) {

            openAuthentication();

            return;
        }

        setLoading(true);

        if (showFeedback) {

            setStatus(
                    "Checking verification...",
                    COLOR_GRAY
            );
        }

        // Refresh the user's information from Firebase.

        user.reload()
                .addOnCompleteListener(task -> {

                    if (!canUpdateScreen()) {
                        return;
                    }

                    setLoading(false);

                    if (task.isSuccessful()) {

                        FirebaseUser refreshedUser =
                                firebaseAuth.getCurrentUser();

                        if (refreshedUser == null) {

                            openAuthentication();

                            return;
                        }

                        if (refreshedUser.isEmailVerified()) {

                            setStatus(
                                    "Email verified successfully",
                                    COLOR_GREEN
                            );

                            refreshTokenAndContinue(
                                    refreshedUser
                            );

                        } else if (showFeedback) {

                            setStatus(
                                    "Email not verified yet. Check your inbox.",
                                    COLOR_RED
                            );
                        }

                    } else {

                        if (task.getException()
                                instanceof FirebaseAuthInvalidUserException) {

                            signOutCurrentAccount();

                            openAuthentication();

                            return;
                        }

                        if (showFeedback) {

                            setStatus(
                                    "Unable to check verification. Try again.",
                                    COLOR_RED
                            );
                        }
                    }
                });
    }


    // =====================================
    // REFRESH FIREBASE TOKEN
    // =====================================

    private void refreshTokenAndContinue(
            FirebaseUser user
    ) {

        setLoading(true);

        user.getIdToken(true)
                .addOnCompleteListener(task -> {

                    if (!canUpdateScreen()) {
                        return;
                    }

                    setLoading(false);

                    if (task.isSuccessful()) {

                        showMessage(
                                "Email verified successfully"
                        );

                        openHome();

                    } else {

                        setStatus(
                                "Email verified. Please retry to continue.",
                                COLOR_RED
                        );
                    }
                });
    }


    // =====================================
    // SAVE RESEND COOLDOWN
    // =====================================

    private void saveCooldown() {

        cooldownUntil =
                System.currentTimeMillis()
                        + RESEND_COOLDOWN;

        verificationPreferences.edit()
                .putLong(
                        "cooldown_" + userUid,
                        cooldownUntil
                )
                .apply();
    }


    // =====================================
    // RESTORE COOLDOWN
    // =====================================

    private void restoreCooldown() {

        cooldownUntil = verificationPreferences.getLong(
                "cooldown_" + userUid,
                0L
        );

        startResendTimer();
    }


    // =====================================
    // RESEND TIMER
    // =====================================

    private void startResendTimer() {

        if (resendTimer != null) {

            resendTimer.cancel();
        }

        long remaining =
                cooldownUntil - System.currentTimeMillis();

        if (remaining <= 0) {

            updateResendButton();

            return;
        }

        updateResendButton();

        resendTimer = new CountDownTimer(
                remaining,
                1000
        ) {

            @Override
            public void onTick(long millisUntilFinished) {

                updateResendButton();
            }

            @Override
            public void onFinish() {

                cooldownUntil = 0L;

                updateResendButton();
            }
        }.start();
    }


    // =====================================
    // UPDATE RESEND BUTTON
    // =====================================

    private void updateResendButton() {

        long remaining = Math.max(
                0L,
                cooldownUntil - System.currentTimeMillis()
        );

        boolean coolingDown = remaining > 0;

        resendVerificationButton.setEnabled(
                !isLoading && !navigating && !coolingDown
        );

        if (coolingDown) {

            long seconds = (remaining + 999) / 1000;

            resendVerificationButton.setText(
                    "Resend Email in " + seconds + "s"
            );

            resendVerificationButton.setAlpha(0.5f);

        } else {

            boolean previouslyRequested =
                    verificationPreferences.contains(
                            "cooldown_" + userUid
                    );

            resendVerificationButton.setText(
                    previouslyRequested
                            ? "Resend Verification Email"
                            : "Send Verification Email"
            );

            resendVerificationButton.setAlpha(
                    isLoading ? 0.5f : 1.0f
            );
        }
    }


    // =====================================
    // LOADING STATE
    // =====================================

    private void setLoading(boolean loading) {

        isLoading = loading;

        verificationProgress.setVisibility(
                loading ? View.VISIBLE : View.GONE
        );

        checkVerificationButton.setEnabled(!loading);

        checkVerificationButton.setAlpha(
                loading ? 0.6f : 1.0f
        );

        verificationLogout.setEnabled(!loading);

        updateResendButton();
    }


    // =====================================
    // STATUS MESSAGE
    // =====================================

    private void setStatus(
            String message,
            int color
    ) {

        verificationStatus.setText(message);

        verificationStatus.setTextColor(color);
    }


    // =====================================
    // LOGOUT CONFIRMATION
    // =====================================

    private void confirmLogout() {

        if (isLoading || navigating) {
            return;
        }

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )
                        .setTitle("Log Out?")
                        .setMessage(
                                "You can sign in again later "
                                        + "to verify your email."
                        )
                        .setNegativeButton(
                                "Cancel",
                                null
                        )
                        .setPositiveButton(
                                "Log Out",
                                (confirmation, which) ->
                                        performLogout()
                        )
                        .create();

        dialog.setOnShowListener(ignored -> {

            dialog.getButton(
                    AlertDialog.BUTTON_NEGATIVE
            ).setTextColor(COLOR_GREEN);

            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setTextColor(COLOR_RED);
        });

        dialog.show();
    }


    // =====================================
    // FIREBASE LOGOUT
    // =====================================

    private void performLogout() {

        if (isLoading || navigating) {
            return;
        }

        setLoading(true);

        signOutCurrentAccount();

        try {

            CredentialManager credentialManager =
                    CredentialManager.create(this);

            credentialManager.clearCredentialStateAsync(

                    new ClearCredentialStateRequest(),

                    new CancellationSignal(),

                    ContextCompat.getMainExecutor(this),

                    new CredentialManagerCallback<
                            Void,
                            ClearCredentialException>() {

                        @Override
                        public void onResult(Void result) {

                            openAuthentication();
                        }

                        @Override
                        public void onError(
                                @NonNull ClearCredentialException e
                        ) {

                            openAuthentication();
                        }
                    }
            );

        } catch (Exception e) {

            openAuthentication();
        }
    }


    // =====================================
    // CHECK ACTIVITY STATE
    // =====================================

    private boolean canUpdateScreen() {

        FirebaseUser user = firebaseAuth.getCurrentUser();

        return !isFinishing()
                && !isDestroyed()
                && !navigating
                && user != null
                && user.getUid().equals(userUid);
    }


    // =====================================
    // OPEN MAIN ACTIVITY
    // =====================================

    private void openHome() {

        FirebaseUser user = firebaseAuth.getCurrentUser();

        if (user == null) {

            openAuthentication();

            return;
        }

        if (!user.isEmailVerified()) {
            return;
        }

        navigateTo(MainActivity.class);
    }


    // =====================================
    // OPEN AUTHENTICATION
    // =====================================

    private void openAuthentication() {

        navigateTo(AuthActivity.class);
    }


    private void navigateTo(Class<?> destination) {

        if (navigating || isFinishing() || isDestroyed()) {
            return;
        }

        navigating = true;

        Intent intent = new Intent(
                this,
                destination
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }


    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.verifyEmailRoot),
                (view, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.ime()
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
    // TOAST
    // =====================================

    private void showMessage(String message) {

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_SHORT
        ).show();
    }


    // =====================================
    // CLEANUP
    // =====================================

    @Override
    protected void onDestroy() {

        if (resendTimer != null) {

            resendTimer.cancel();
        }

        super.onDestroy();
    }
}