package com.ridvan.fitx;

import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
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
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.FirebaseUser;
import androidx.core.splashscreen.SplashScreen;

public class AuthActivity extends AppCompatActivity {

    private EditText emailInput;
    private EditText passwordInput;

    private Button signInButton;
    private Button googleSignInButton;

    private TextView togglePassword;
    private TextView forgotPassword;
    private TextView signUpText;

    private ProgressBar authProgress;

    private FirebaseAuth firebaseAuth;

    private CredentialManager credentialManager;
    private CancellationSignal googleCancellation;

    private boolean passwordVisible = false;
    private boolean isLoading = false;
    private boolean navigating = false;
    private boolean checkingDeletionState = false;

    private boolean keepStartupSplash = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splashScreen =
                SplashScreen.installSplashScreen(this);

        super.onCreate(savedInstanceState);

        splashScreen.setKeepOnScreenCondition(
                () -> keepStartupSplash
                        && !isFinishing()
                        && !isDestroyed()
        );

// Prevent an indefinitely retained splash
// if the server verification takes too long.

        new android.os.Handler(
                android.os.Looper.getMainLooper()
        ).postDelayed(() -> {

            keepStartupSplash = false;

        }, 5000L);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_auth);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.authRoot),
                (view, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.ime()
                    );

                    view.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                }
        );

        // Initialize Firebase

        firebaseAuth = FirebaseAuth.getInstance();

        // Initialize Credential Manager

        credentialManager = CredentialManager.create(this);

        // Initialize UI

        initializeViews();

        // Configure click listeners

        setupListeners();
    }


    // =====================================
    // PERSISTENT LOGIN
    // =====================================

    // =====================================
// PERSISTENT LOGIN AND DELETION RECOVERY
// =====================================

    @Override
    protected void onStart() {

        super.onStart();

        if (navigating || checkingDeletionState) {

            return;
        }

        if (AccountDeletionManager
                .needsLocalRecovery(this)) {

            openDeletionRecovery();

            return;
        }

        if (firebaseAuth.getCurrentUser() != null) {

            openHome();

        } else {

            keepStartupSplash = false;
        }
    }


    // =====================================
    // INITIALIZE VIEWS
    // =====================================

    private void initializeViews() {

        emailInput = findViewById(R.id.emailInput);

        passwordInput = findViewById(R.id.passwordInput);

        signInButton = findViewById(R.id.signInButton);

        googleSignInButton =
                findViewById(R.id.googleSignInButton);

        togglePassword = findViewById(R.id.togglePassword);

        forgotPassword = findViewById(R.id.forgotPassword);

        signUpText = findViewById(R.id.signUpText);

        authProgress = findViewById(R.id.authProgress);
    }


    // =====================================
    // CLICK LISTENERS
    // =====================================

    private void setupListeners() {

        signInButton.setOnClickListener(v -> signIn());

        togglePassword.setOnClickListener(
                v -> togglePasswordVisibility()
        );

        forgotPassword.setOnClickListener(
                v -> resetPassword()
        );

        googleSignInButton.setOnClickListener(
                v -> signInWithGoogle()
        );

        signUpText.setOnClickListener(v -> {

            if (isLoading || navigating) {
                return;
            }

            Intent intent = new Intent(
                    AuthActivity.this,
                    RegisterActivity.class
            );

            startActivity(intent);
        });

        passwordInput.setOnEditorActionListener(
                (view, actionId, event) -> {

                    if (actionId == EditorInfo.IME_ACTION_DONE) {

                        signIn();

                        return true;
                    }

                    return false;
                }
        );
    }


    // =====================================
    // EMAIL SIGN IN
    // =====================================

    private void signIn() {

        if (isLoading || navigating) {
            return;
        }

        String email = emailInput.getText()
                .toString().trim();

        String password = passwordInput.getText()
                .toString();

        // Validate email

        if (email.isEmpty()) {

            emailInput.setError("Enter your email address");

            emailInput.requestFocus();

            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {

            emailInput.setError("Enter a valid email address");

            emailInput.requestFocus();

            return;
        }

        // Validate password

        if (password.isEmpty()) {

            passwordInput.setError("Enter your password");

            passwordInput.requestFocus();

            return;
        }

        setLoading(true);

        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {

                    setLoading(false);

                    if (task.isSuccessful()) {

                        showMessage("Welcome to FitX");

                        openHome();

                    } else {

                        if (task.getException()
                                instanceof FirebaseNetworkException) {

                            showMessage(
                                    "Check your internet connection"
                            );

                        } else {

                            showMessage(
                                    "Unable to sign in. Check your credentials."
                            );
                        }
                    }
                });
    }


    // =====================================
    // GOOGLE SIGN IN
    // =====================================

    private void signInWithGoogle() {

        if (isLoading || navigating) {
            return;
        }

        setLoading(true);

        // Create Google Sign-In option

        GetSignInWithGoogleOption googleOption =
                new GetSignInWithGoogleOption.Builder(
                        getString(R.string.default_web_client_id)
                ).build();

        // Create credential request

        GetCredentialRequest request =
                new GetCredentialRequest.Builder()
                        .addCredentialOption(googleOption)
                        .build();

        googleCancellation = new CancellationSignal();

        // Open Google account chooser

        credentialManager.getCredentialAsync(

                this,

                request,

                googleCancellation,

                ContextCompat.getMainExecutor(this),

                new CredentialManagerCallback<
                        GetCredentialResponse,
                        GetCredentialException>() {

                    @Override
                    public void onResult(
                            @NonNull GetCredentialResponse result
                    ) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        handleGoogleCredential(
                                result.getCredential()
                        );
                    }

                    @Override
                    public void onError(
                            @NonNull GetCredentialException e
                    ) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        setLoading(false);

                        if (e instanceof
                                GetCredentialCancellationException) {

                            return;
                        }

                        Log.e(
                                "FitXAuth",
                                "Google Sign-In error",
                                e
                        );

                        showMessage(
                                "Google Sign-In failed. Please try again."
                        );
                    }
                }
        );
    }


    // =====================================
    // HANDLE GOOGLE CREDENTIAL
    // =====================================

    private void handleGoogleCredential(
            Credential credential
    ) {

        if (credential instanceof CustomCredential
                && GoogleIdTokenCredential
                .TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                .equals(credential.getType())) {

            try {

                GoogleIdTokenCredential googleCredential =
                        GoogleIdTokenCredential.createFrom(
                                credential.getData()
                        );

                String idToken =
                        googleCredential.getIdToken();

                authenticateGoogleWithFirebase(idToken);

            } catch (Exception e) {

                setLoading(false);

                Log.e(
                        "FitXAuth",
                        "Google credential parsing failed",
                        e
                );

                showMessage(
                        "Unable to process Google account"
                );
            }

        } else {

            setLoading(false);

            showMessage("Unsupported Google credential");
        }
    }


    // =====================================
    // AUTHENTICATE GOOGLE WITH FIREBASE
    // =====================================

    private void authenticateGoogleWithFirebase(
            String idToken
    ) {

        AuthCredential credential =
                GoogleAuthProvider.getCredential(
                        idToken,
                        null
                );

        firebaseAuth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {

                    setLoading(false);

                    if (task.isSuccessful()) {

                        showMessage("Welcome to FitX");

                        openHome();

                    } else {

                        Log.e(
                                "FitXAuth",
                                "Firebase Google authentication failed",
                                task.getException()
                        );

                        if (task.getException()
                                instanceof FirebaseNetworkException) {

                            showMessage(
                                    "Check your internet connection"
                            );

                        } else {

                            showMessage(
                                    "Google authentication failed"
                            );
                        }
                    }
                });
    }


    // =====================================
    // PASSWORD VISIBILITY
    // =====================================

    private void togglePasswordVisibility() {

        if (passwordVisible) {

            passwordInput.setTransformationMethod(
                    PasswordTransformationMethod.getInstance()
            );

            togglePassword.setText("Show");

            passwordVisible = false;

        } else {

            passwordInput.setTransformationMethod(
                    HideReturnsTransformationMethod.getInstance()
            );

            togglePassword.setText("Hide");

            passwordVisible = true;
        }

        passwordInput.setSelection(
                passwordInput.getText().length()
        );
    }


    // =====================================
    // PASSWORD RESET
    // =====================================

    private void resetPassword() {

        if (isLoading || navigating) {
            return;
        }

        String email = emailInput.getText()
                .toString().trim();

        if (email.isEmpty()) {

            emailInput.setError(
                    "Enter your email address first"
            );

            emailInput.requestFocus();

            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {

            emailInput.setError(
                    "Enter a valid email address"
            );

            return;
        }

        setLoading(true);

        firebaseAuth.sendPasswordResetEmail(email)
                .addOnCompleteListener(this, task -> {

                    setLoading(false);

                    if (task.isSuccessful()) {

                        showMessage(
                                "If an account exists, a reset email will be sent"
                        );

                    } else {

                        if (task.getException()
                                instanceof FirebaseNetworkException) {

                            showMessage(
                                    "Check your internet connection"
                            );

                        } else {

                            showMessage(
                                    "Unable to process request. Please try again."
                            );
                        }
                    }
                });
    }


    // =====================================
    // LOADING STATE
    // =====================================

    private void setLoading(boolean loading) {

        isLoading = loading;

        authProgress.setVisibility(
                loading ? View.VISIBLE : View.GONE
        );

        signInButton.setEnabled(!loading);

        googleSignInButton.setEnabled(!loading);

        forgotPassword.setEnabled(!loading);

        signUpText.setEnabled(!loading);

        togglePassword.setEnabled(!loading);

        emailInput.setEnabled(!loading);

        passwordInput.setEnabled(!loading);

        signInButton.setAlpha(
                loading ? 0.6f : 1.0f
        );

        googleSignInButton.setAlpha(
                loading ? 0.6f : 1.0f
        );
    }


    // =====================================
    // OPEN MAIN ACTIVITY
    // =====================================

    // =====================================
// AUTHENTICATED USER ROUTING
// =====================================
// =====================================
// AUTHENTICATED USER ROUTING
// =====================================

    private void openHome() {

        if (navigating
                || checkingDeletionState
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        // CHECK PENDING LOCAL CLEANUP

        if (AccountDeletionManager
                .needsLocalRecovery(this)) {

            openDeletionRecovery();

            return;
        }

        FirebaseUser user =
                firebaseAuth.getCurrentUser();

        if (user == null) {

            keepStartupSplash = false;

            return;
        }

        final String uid = user.getUid();

        // CHECK LOCAL ACCOUNT DELETION STATE

        if (AccountDeletionState.isDeleting(
                this,
                uid
        )) {

            openDeletionRecovery();

            return;
        }

        // REQUIRE EMAIL VERIFICATION

        if (!user.isEmailVerified()) {

            navigateToAccountScreen(
                    VerifyEmailActivity.class
            );

            return;
        }

        // PRESERVE OFFLINE-FIRST FUNCTIONALITY

        if (!NetworkUtils.hasInternet(this)) {

            navigateToAccountScreen(
                    MainActivity.class
            );

            return;
        }

        // CHECK SERVER-SIDE DELETION STATE

        checkingDeletionState = true;

        setLoading(true);

        AccountDeletionManager
                .checkServerDeletionState(this, uid)

                .addOnCompleteListener(task -> {

                    checkingDeletionState = false;

                    if (isFinishing() || isDestroyed()) {

                        return;
                    }

                    setLoading(false);

                    FirebaseUser currentUser =
                            firebaseAuth.getCurrentUser();

                    if (currentUser == null
                            || !uid.equals(
                            currentUser.getUid()
                    )) {

                        keepStartupSplash = false;

                        return;
                    }
                    // CHECK WHETHER DELETION IS PENDING

                    if (AccountDeletionState.isDeleting(
                            this,
                            uid
                    )) {

                        openDeletionRecovery();

                        return;
                    }

                    if (task.isSuccessful()) {

                        if (Boolean.TRUE.equals(
                                task.getResult()
                        )) {

                            openDeletionRecovery();

                            return;
                        }

                        navigateToAccountScreen(
                                MainActivity.class
                        );

                    } else {

                        // Preserve access if the connection
                        // was lost during the server check.

                        if (!NetworkUtils.hasInternet(this)) {

                            navigateToAccountScreen(
                                    MainActivity.class
                            );

                            return;
                        }

                        keepStartupSplash = false;

                        showMessage(
                                "Unable to verify account status. "
                                        + "Please reopen FitX and retry."
                        );
                    }
                });
    }


    // =====================================
    // TOAST MESSAGE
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

        if (googleCancellation != null) {

            googleCancellation.cancel();
        }

        super.onDestroy();
    }
    // =====================================
// OPEN ACCOUNT DELETION RECOVERY
// =====================================

    private void openDeletionRecovery() {

        navigateToAccountScreen(
                AccountDeletionRecoveryActivity.class
        );
    }


// =====================================
// CENTRALIZED ACCOUNT NAVIGATION
// =====================================

    private void navigateToAccountScreen(
            Class<?> destination) {

        if (navigating
                || isFinishing()
                || isDestroyed()) {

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
}