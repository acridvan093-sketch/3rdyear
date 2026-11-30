package com.ridvan.fitx;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;

public class RegisterActivity extends AppCompatActivity {

    // =====================================
    // PASSWORD POLICY
    // =====================================

    private static final int MIN_PASSWORD_LENGTH = 8;

    private static final int COLOR_GREEN =
            Color.parseColor("#53ED8D");

    private static final int COLOR_GRAY =
            Color.parseColor("#92999D");

    private static final int COLOR_RED =
            Color.parseColor("#FF7777");

    // =====================================
    // INPUT FIELDS
    // =====================================

    private EditText registerEmail;
    private EditText registerPassword;
    private EditText confirmPassword;

    private TextView toggleRegisterPassword;
    private TextView toggleConfirmPassword;

    private TextView registerBack;
    private TextView backToLogin;

    // =====================================
    // PASSWORD REQUIREMENT VIEWS
    // =====================================

    private TextView passwordLengthRule;
    private TextView passwordUppercaseRule;
    private TextView passwordLowercaseRule;
    private TextView passwordNumberRule;

    private TextView passwordMatchStatus;

    // =====================================
    // REGISTRATION
    // =====================================

    private Button createAccountButton;
    private ProgressBar registerProgress;

    private FirebaseAuth firebaseAuth;

    private boolean isLoading = false;
    private boolean navigating = false;


    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_register);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.registerRoot),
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

        // Initialize UI

        initializeViews();

        // Configure listeners

        setupListeners();

        // Initialize password requirements

        updatePasswordRequirements();

        updatePasswordMatchStatus();
    }


    // =====================================
    // INITIALIZE VIEWS
    // =====================================

    private void initializeViews() {

        registerEmail =
                findViewById(R.id.registerEmail);

        registerPassword =
                findViewById(R.id.registerPassword);

        confirmPassword =
                findViewById(R.id.confirmPassword);

        toggleRegisterPassword =
                findViewById(R.id.toggleRegisterPassword);

        toggleConfirmPassword =
                findViewById(R.id.toggleConfirmPassword);

        registerBack =
                findViewById(R.id.registerBack);

        backToLogin =
                findViewById(R.id.backToLogin);

        createAccountButton =
                findViewById(R.id.createAccountButton);

        registerProgress =
                findViewById(R.id.registerProgress);

        // Password requirement indicators

        passwordLengthRule =
                findViewById(R.id.passwordLengthRule);

        passwordUppercaseRule =
                findViewById(R.id.passwordUppercaseRule);

        passwordLowercaseRule =
                findViewById(R.id.passwordLowercaseRule);

        passwordNumberRule =
                findViewById(R.id.passwordNumberRule);

        passwordMatchStatus =
                findViewById(R.id.passwordMatchStatus);
    }


    // =====================================
    // CLICK LISTENERS
    // =====================================

    private void setupListeners() {

        createAccountButton.setOnClickListener(
                v -> createAccount()
        );

        toggleRegisterPassword.setOnClickListener(
                v -> togglePasswordVisibility(
                        registerPassword,
                        toggleRegisterPassword
                )
        );

        toggleConfirmPassword.setOnClickListener(
                v -> togglePasswordVisibility(
                        confirmPassword,
                        toggleConfirmPassword
                )
        );

        registerBack.setOnClickListener(
                v -> returnToLogin()
        );

        backToLogin.setOnClickListener(
                v -> returnToLogin()
        );

        confirmPassword.setOnEditorActionListener(
                (view, actionId, event) -> {

                    if (actionId == EditorInfo.IME_ACTION_DONE) {

                        createAccount();

                        return true;
                    }

                    return false;
                }
        );

        // Android back button

        getOnBackPressedDispatcher().addCallback(
                this,

                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        returnToLogin();
                    }
                }
        );

        // Live password validation

        setupPasswordWatchers();
    }


    // =====================================
    // LIVE PASSWORD WATCHERS
    // =====================================

    private void setupPasswordWatchers() {

        registerPassword.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after
                    ) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count
                    ) {

                        registerPassword.setError(null);

                        updatePasswordRequirements();

                        updatePasswordMatchStatus();
                    }

                    @Override
                    public void afterTextChanged(Editable s) {
                    }
                }
        );

        confirmPassword.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after
                    ) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count
                    ) {

                        confirmPassword.setError(null);

                        updatePasswordMatchStatus();
                    }

                    @Override
                    public void afterTextChanged(Editable s) {
                    }
                }
        );
    }


    // =====================================
    // PASSWORD REQUIREMENT CHECKS
    // =====================================

    private boolean hasMinimumLength(String password) {

        return password.codePointCount(
                0,
                password.length()
        ) >= MIN_PASSWORD_LENGTH;
    }

    private boolean hasUppercase(String password) {

        for (int i = 0; i < password.length(); i++) {

            char character = password.charAt(i);

            if (character >= 'A' && character <= 'Z') {

                return true;
            }
        }

        return false;
    }

    private boolean hasLowercase(String password) {

        for (int i = 0; i < password.length(); i++) {

            char character = password.charAt(i);

            if (character >= 'a' && character <= 'z') {

                return true;
            }
        }

        return false;
    }

    private boolean hasNumber(String password) {

        for (int i = 0; i < password.length(); i++) {

            char character = password.charAt(i);

            if (character >= '0' && character <= '9') {

                return true;
            }
        }

        return false;
    }


    // =====================================
    // UPDATE LIVE PASSWORD REQUIREMENTS
    // =====================================

    private void updatePasswordRequirements() {

        String password = registerPassword.getText()
                .toString();

        updateRequirement(
                passwordLengthRule,
                hasMinimumLength(password),
                "At least 8 characters"
        );

        updateRequirement(
                passwordUppercaseRule,
                hasUppercase(password),
                "At least one uppercase letter"
        );

        updateRequirement(
                passwordLowercaseRule,
                hasLowercase(password),
                "At least one lowercase letter"
        );

        updateRequirement(
                passwordNumberRule,
                hasNumber(password),
                "At least one number"
        );
    }

    private void updateRequirement(
            TextView requirementView,
            boolean satisfied,
            String requirementText
    ) {

        if (satisfied) {

            requirementView.setText(
                    "✓ " + requirementText
            );

            requirementView.setTextColor(COLOR_GREEN);

        } else {

            requirementView.setText(
                    "○ " + requirementText
            );

            requirementView.setTextColor(COLOR_GRAY);
        }
    }


    // =====================================
    // PASSWORD MATCH INDICATOR
    // =====================================

    private void updatePasswordMatchStatus() {

        String password = registerPassword.getText()
                .toString();

        String confirmation = confirmPassword.getText()
                .toString();

        if (confirmation.isEmpty()) {

            passwordMatchStatus.setVisibility(View.GONE);

            return;
        }

        passwordMatchStatus.setVisibility(View.VISIBLE);

        if (password.equals(confirmation)) {

            passwordMatchStatus.setText(
                    "✓ Passwords match"
            );

            passwordMatchStatus.setTextColor(COLOR_GREEN);

        } else {

            passwordMatchStatus.setText(
                    "Passwords do not match"
            );

            passwordMatchStatus.setTextColor(COLOR_RED);
        }
    }


    // =====================================
    // VALIDATE PASSWORD POLICY
    // =====================================

    private String validatePassword(String password) {

        if (password.isEmpty()) {

            return "Enter your password";
        }

        if (!hasMinimumLength(password)) {

            return "Use at least 8 characters";
        }

        if (!hasUppercase(password)) {

            return "Include at least one uppercase letter";
        }

        if (!hasLowercase(password)) {

            return "Include at least one lowercase letter";
        }

        if (!hasNumber(password)) {

            return "Include at least one number";
        }

        // Special characters are optional.

        return null;
    }


    // =====================================
    // CREATE ACCOUNT
    // =====================================

    private void createAccount() {

        if (isLoading || navigating) {
            return;
        }

        String email = registerEmail.getText()
                .toString().trim();

        String password = registerPassword.getText()
                .toString();

        String confirmation = confirmPassword.getText()
                .toString();

        // Validate email

        if (email.isEmpty()) {

            registerEmail.setError(
                    "Enter your email address"
            );

            registerEmail.requestFocus();

            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {

            registerEmail.setError(
                    "Enter a valid email address"
            );

            registerEmail.requestFocus();

            return;
        }

        // Validate password policy

        String passwordError = validatePassword(password);

        if (passwordError != null) {

            registerPassword.setError(passwordError);

            registerPassword.requestFocus();

            return;
        }

        // Validate confirmation

        if (confirmation.isEmpty()) {

            confirmPassword.setError(
                    "Confirm your password"
            );

            confirmPassword.requestFocus();

            return;
        }

        if (!password.equals(confirmation)) {

            confirmPassword.setError(
                    "Passwords do not match"
            );

            confirmPassword.requestFocus();

            return;
        }

        // Start Firebase registration

        setLoading(true);

        firebaseAuth.createUserWithEmailAndPassword(
                email,
                password

        ).addOnCompleteListener(this, task -> {

            setLoading(false);

            if (task.isSuccessful()) {

                showMessage(
                        "Account created successfully"
                );

                openHome();

            } else {

                handleRegistrationError(
                        task.getException()
                );
            }
        });
    }


    // =====================================
    // REGISTRATION ERRORS
    // =====================================

    private void handleRegistrationError(
            Exception exception
    ) {

        if (exception instanceof FirebaseNetworkException) {

            showMessage(
                    "Check your internet connection"
            );

        } else if (exception instanceof
                FirebaseAuthWeakPasswordException) {

            registerPassword.setError(
                    "Password does not meet the required security policy"
            );

            registerPassword.requestFocus();

        } else if (exception instanceof
                FirebaseAuthUserCollisionException) {

            showMessage(
                    "Unable to create account. Try signing in."
            );

        } else {

            showMessage(
                    "Unable to create account. Please try again."
            );
        }
    }


    // =====================================
    // PASSWORD VISIBILITY
    // =====================================

    private void togglePasswordVisibility(
            EditText passwordField,
            TextView toggleButton
    ) {

        boolean hidden =
                passwordField.getTransformationMethod()
                        instanceof PasswordTransformationMethod;

        if (hidden) {

            passwordField.setTransformationMethod(
                    HideReturnsTransformationMethod.getInstance()
            );

            toggleButton.setText("Hide");

        } else {

            passwordField.setTransformationMethod(
                    PasswordTransformationMethod.getInstance()
            );

            toggleButton.setText("Show");
        }

        passwordField.setSelection(
                passwordField.getText().length()
        );
    }


    // =====================================
    // LOADING STATE
    // =====================================

    private void setLoading(boolean loading) {

        isLoading = loading;

        registerProgress.setVisibility(
                loading ? View.VISIBLE : View.GONE
        );

        createAccountButton.setEnabled(!loading);

        registerEmail.setEnabled(!loading);

        registerPassword.setEnabled(!loading);

        confirmPassword.setEnabled(!loading);

        toggleRegisterPassword.setEnabled(!loading);

        toggleConfirmPassword.setEnabled(!loading);

        registerBack.setEnabled(!loading);

        backToLogin.setEnabled(!loading);

        createAccountButton.setAlpha(
                loading ? 0.6f : 1.0f
        );
    }


    // =====================================
    // RETURN TO LOGIN
    // =====================================

    private void returnToLogin() {

        if (isLoading || navigating) {
            return;
        }

        finish();
    }


    // =====================================
    // OPEN MAIN ACTIVITY
    // =====================================
    // =====================================
// ROUTE NEWLY REGISTERED USER
// =====================================

    private void openHome() {

        if (navigating) {
            return;
        }

        FirebaseUser user = firebaseAuth.getCurrentUser();

        if (user == null) {

            showMessage("Account session unavailable");

            return;
        }

        navigating = true;

        Intent intent;

        if (user.isEmailVerified()) {

            intent = new Intent(
                    RegisterActivity.this,
                    MainActivity.class
            );

        } else {

            intent = new Intent(
                    RegisterActivity.this,
                    VerifyEmailActivity.class
            );

            intent.putExtra(
                    VerifyEmailActivity.EXTRA_NEW_ACCOUNT,
                    true
            );
        }

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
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
}