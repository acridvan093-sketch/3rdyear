package com.ridvan.fitx;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.graphics.Insets;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import androidx.activity.OnBackPressedCallback;
public class AccountDeletionRecoveryActivity
        extends AppCompatActivity {

    private TextView recoveryDescription;
    private TextView recoveryStatus;

    private ProgressBar recoveryProgress;

    private Button continueButton;
    private Button exitButton;

    private String recoveryUid;

    private boolean busy = false;

    private CancellationSignal googleCancellation;

    private static final int COLOR_GREEN =
            Color.parseColor("#53ED8D");

    private static final int COLOR_GRAY =
            Color.parseColor("#A3A3A3");

    private static final int COLOR_RED =
            Color.parseColor("#FF7777");

    // =====================================
    // INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(
                R.layout.activity_account_deletion_recovery
        );

        setupWindowInsets();

        recoveryDescription =
                findViewById(R.id.recoveryDescription);

        recoveryStatus =
                findViewById(R.id.recoveryStatus);

        recoveryProgress =
                findViewById(R.id.recoveryProgress);

        continueButton =
                findViewById(R.id.recoveryContinueButton);

        exitButton =
                findViewById(R.id.recoveryExitButton);

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        recoveryUid =
                user != null
                        ? user.getUid()
                        : null;

        continueButton.setOnClickListener(
                view -> continueRecovery()
        );

        exitButton.setOnClickListener(
                view -> exitRecovery()
        );
        // PREVENT RETURN TO A DELETING ACCOUNT

        getOnBackPressedDispatcher().addCallback(
                this,

                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        if (!busy) {

                            exitRecovery();
                        }
                    }
                }
        );

        configureRecovery();
    }

    // =====================================
    // CONFIGURE RECOVERY MODE
    // =====================================

    private void configureRecovery() {
        if (AccountDeletionManager.isDeletionRunning()) {

            setStatus(
                    "Account deletion is already in progress.",
                    COLOR_GRAY
            );
        }
        if (AccountDeletionManager
                .needsLocalRecovery(this)) {

            recoveryDescription.setText(
                    "An earlier account deletion requires "
                            + "final local storage cleanup."
            );

            continueButton.setText(
                    "Complete Cleanup"
            );

            exitButton.setVisibility(View.GONE);

            return;
        }

        if (recoveryUid == null
                || !AccountDeletionManager.hasPendingDeletion(
                this,
                recoveryUid
        )) {

            returnToAuthentication();

            return;
        }

        recoveryDescription.setText(
                "Your previous account deletion was "
                        + "interrupted. Verify your identity "
                        + "again to finish removing your account."
        );
        exitButton.setVisibility(View.VISIBLE);

        exitButton.setText("Sign Out");

        continueButton.setText(
                "Continue Deletion"
        );
    }

    // =====================================
    // CONTINUE RECOVERY
    // =====================================

    private void continueRecovery() {

        if (busy) {

            return;
        }
        if (AccountDeletionManager.isDeletionRunning()) {

            setStatus(
                    "An account deletion operation is "
                            + "already running. Please check "
                            + "your internet connection.",
                    COLOR_GRAY
            );

            return;
        }

        if (AccountDeletionManager
                .needsLocalRecovery(this)) {

            startLocalRecovery();

            return;
        }

        if (recoveryUid == null) {

            returnToAuthentication();

            return;
        }

        showVerificationOptions();
    }

    // =====================================
    // CHOOSE REAUTHENTICATION METHOD
    // =====================================

    private void showVerificationOptions() {

        boolean passwordSupported =
                AccountReauthenticationManager
                        .supportsPassword();

        boolean googleSupported =
                AccountReauthenticationManager
                        .supportsGoogle();

        if (passwordSupported && googleSupported) {

            String[] methods = {
                    "Verify with password",
                    "Verify with Google"
            };

            AlertDialog dialog =
                    new AlertDialog.Builder(this)
                            .setTitle("Confirm your identity")
                            .setItems(
                                    methods,
                                    (d, which) -> {

                                        if (which == 0) {

                                            showPasswordDialog();

                                        } else {

                                            verifyWithGoogle();
                                        }
                                    }
                            )
                            .setNegativeButton(
                                    "Cancel",
                                    null
                            )
                            .create();

            dialog.show();

            applyMintButtons(dialog);

        } else if (passwordSupported) {

            showPasswordDialog();

        } else if (googleSupported) {

            verifyWithGoogle();

        } else {

            setStatus(
                    "No supported authentication method.",
                    COLOR_RED
            );
        }
    }

    // =====================================
    // PASSWORD VERIFICATION DIALOG
    // =====================================

    private void showPasswordDialog() {

        EditText passwordInput =
                new EditText(this);

        passwordInput.setSingleLine(true);

        passwordInput.setHint(
                "Enter your password"
        );

        passwordInput.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        passwordInput.setSaveEnabled(false);

        LinearLayout container =
                new LinearLayout(this);

        container.setOrientation(
                LinearLayout.VERTICAL
        );

        int padding = dp(24);

        container.setPadding(
                padding,
                dp(8),
                padding,
                dp(8)
        );

        container.addView(
                passwordInput,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                )
        );

        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle("Confirm your password")
                        .setMessage(
                                "Verify your identity to "
                                        + "complete account deletion."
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

        dialog.show();

        applyMintButtons(dialog);

        dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
        ).setOnClickListener(view -> {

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

            setBusy(true);

            setStatus(
                    "Verifying your identity...",
                    COLOR_GRAY
            );

            AccountReauthenticationManager
                    .reauthenticateWithPassword(
                            this,
                            recoveryUid,
                            password,
                            createReauthenticationCallback()
                    );
        });
    }

    // =====================================
    // GOOGLE VERIFICATION
    // =====================================

    private void verifyWithGoogle() {

        setBusy(true);

        setStatus(
                "Verifying your Google account...",
                COLOR_GRAY
        );

        googleCancellation =
                AccountReauthenticationManager
                        .reauthenticateWithGoogle(
                                this,
                                recoveryUid,
                                createReauthenticationCallback()
                        );
    }

    // =====================================
    // REAUTHENTICATION CALLBACK
    // =====================================

    private AccountReauthenticationManager.Callback
    createReauthenticationCallback() {

        return new AccountReauthenticationManager.Callback() {

            @Override
            public void onSuccess(String uid) {

                if (!canUpdateScreen()) {

                    return;
                }

                startAccountDeletion(uid);
            }

            @Override
            public void onFailure(String message) {

                if (!canUpdateScreen()) {

                    return;
                }

                setBusy(false);

                setStatus(
                        message,
                        COLOR_RED
                );
            }

            @Override
            public void onCancelled() {

                if (!canUpdateScreen()) {

                    return;
                }

                setBusy(false);

                setStatus(
                        "Verification cancelled.",
                        COLOR_GRAY
                );
            }
        };
    }

    // =====================================
    // RESUME ACCOUNT DELETION
    // =====================================

    private void startAccountDeletion(
            String uid) {

        setBusy(true);

        AccountDeletionManager.deleteVerifiedAccount(
                this,
                uid,
                createDeletionCallback()
        );
    }

    // =====================================
    // RESUME LOCAL CLEANUP
    // =====================================

    private void startLocalRecovery() {

        setBusy(true);

        AccountDeletionManager.recoverPendingLocalData(
                this,
                createDeletionCallback()
        );
    }

    // =====================================
    // DELETION CALLBACK
    // =====================================

    private AccountDeletionManager.Callback
    createDeletionCallback() {

        return new AccountDeletionManager.Callback() {

            @Override
            public void onProgress(String message) {

                if (canUpdateScreen()) {

                    setStatus(
                            message,
                            COLOR_GRAY
                    );
                }
            }

            @Override
            public void onSuccess() {

                if (!canUpdateScreen()) {

                    return;
                }

                setBusy(false);

                returnToAuthentication();
            }

            @Override
            public void onFailure(String message) {

                if (!canUpdateScreen()) {

                    return;
                }

                setBusy(false);

                setStatus(
                        message,
                        COLOR_RED
                );
            }
        };
    }

    // =====================================
    // EXIT RECOVERY WITHOUT CANCELLING
    // THE PERSISTED DELETION REQUEST
    // =====================================

    private void exitRecovery() {

        if (busy) {

            return;
        }
        if (AccountDeletionManager
                .needsLocalRecovery(this)) {

            setStatus(
                    "Complete the pending local cleanup first.",
                    COLOR_RED
            );

            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance()
                        .getCurrentUser();

        if (user != null
                && recoveryUid != null
                && recoveryUid.equals(user.getUid())) {

            DailyReminderScheduler.onUserLogout(this);

            ActivityCaloriesManager.resetForAccountChange();

            FirebaseSyncManager.shutdown();

            FirebaseAuth.getInstance().signOut();
        }

        returnToAuthentication();
    }

    // =====================================
    // RETURN TO AUTHENTICATION
    // =====================================

    private void returnToAuthentication() {

        Intent intent =
                new Intent(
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
    // LOADING STATE
    // =====================================

    private void setBusy(boolean loading) {

        busy = loading;

        recoveryProgress.setVisibility(
                loading
                        ? View.VISIBLE
                        : View.GONE
        );

        continueButton.setEnabled(!loading);

        exitButton.setEnabled(!loading);
    }

    private void setStatus(
            String message,
            int color) {

        recoveryStatus.setText(message);

        recoveryStatus.setTextColor(color);
    }

    private boolean canUpdateScreen() {

        return !isFinishing()
                && !isDestroyed();
    }

    // =====================================
    // DIALOG COLORS
    // =====================================

    private void applyMintButtons(
            AlertDialog dialog) {

        if (dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
        ) != null) {

            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setTextColor(COLOR_GREEN);
        }

        if (dialog.getButton(
                AlertDialog.BUTTON_NEGATIVE
        ) != null) {

            dialog.getButton(
                    AlertDialog.BUTTON_NEGATIVE
            ).setTextColor(COLOR_GREEN);
        }
    }

    private int dp(int value) {

        return Math.round(
                value
                        * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        View root =
                findViewById(R.id.recoveryRoot);

        ViewCompat.setOnApplyWindowInsetsListener(
                root,
                (view, windowInsets) -> {

                    Insets bars =
                            windowInsets.getInsets(
                                    WindowInsetsCompat.Type.systemBars()
                            );

                    view.setPadding(
                            dp(28) + bars.left,
                            dp(28) + bars.top,
                            dp(28) + bars.right,
                            dp(28) + bars.bottom
                    );

                    return windowInsets;
                }
        );
    }

    // =====================================
    // ACTIVITY CLEANUP
    // =====================================

    @Override
    protected void onDestroy() {

        if (googleCancellation != null) {

            googleCancellation.cancel();

            googleCancellation = null;
        }

        super.onDestroy();
    }
}