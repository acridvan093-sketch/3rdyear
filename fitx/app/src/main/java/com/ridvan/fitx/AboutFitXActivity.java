package com.ridvan.fitx;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.oss.licenses.OssLicensesMenuActivity;

public class AboutFitXActivity extends AppCompatActivity {

    // =====================================
    // DEVELOPER INFORMATION
    // =====================================

    private static final String DEVELOPER_EMAIL =
            "acridvan094@gmail.com";

    private TextView appVersion;
    private TextView contactEmail;
    private TextView contactButton;

    // =====================================
    // ACTIVITY INITIALIZATION
    // =====================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(R.layout.activity_about_fitx);

        appVersion =
                findViewById(R.id.aboutVersion);

        contactEmail =
                findViewById(R.id.aboutContactEmail);

        contactButton =
                findViewById(R.id.aboutContactButton);

        findViewById(R.id.aboutBackButton)
                .setOnClickListener(view -> finish());

        setupAppVersion();

        setupContactDeveloper();

        setupLegalInformation();

        setupWindowInsets();
    }

    // =====================================
    // DISPLAY CURRENT APP VERSION
    // =====================================

    private void setupAppVersion() {

        String versionName = "Unavailable";

        try {

            PackageInfo packageInfo;

            if (Build.VERSION.SDK_INT >= 33) {

                packageInfo =
                        getPackageManager().getPackageInfo(
                                getPackageName(),
                                PackageManager.PackageInfoFlags.of(0)
                        );

            } else {

                packageInfo =
                        getPackageManager().getPackageInfo(
                                getPackageName(),
                                0
                        );
            }

            if (packageInfo.versionName != null) {

                versionName = packageInfo.versionName;
            }

        } catch (PackageManager.NameNotFoundException ignored) {

            // Use fallback version text.
        }

        appVersion.setText(
                "Version " + versionName
        );
    }

    // =====================================
    // CONTACT DEVELOPER
    // =====================================

    private void setupContactDeveloper() {

        boolean hasEmail =
                !DEVELOPER_EMAIL.trim().isEmpty();

        if (hasEmail) {

            contactEmail.setText(DEVELOPER_EMAIL);

            contactButton.setVisibility(View.VISIBLE);

            contactButton.setOnClickListener(
                    view -> openEmailApp()
            );

        } else {

            contactEmail.setText(
                    "Contact email coming soon"
            );

            contactButton.setVisibility(View.GONE);
        }
    }

    // =====================================
    // OPEN EMAIL APPLICATION
    // =====================================

    private void openEmailApp() {

        Intent emailIntent = new Intent(
                Intent.ACTION_SENDTO
        );

        emailIntent.setData(
                Uri.fromParts(
                        "mailto",
                        DEVELOPER_EMAIL,
                        null
                )
        );

        emailIntent.putExtra(
                Intent.EXTRA_EMAIL,
                new String[]{DEVELOPER_EMAIL}
        );

        emailIntent.putExtra(
                Intent.EXTRA_SUBJECT,
                "FitX - Feedback / Bug Report"
        );

        emailIntent.putExtra(
                Intent.EXTRA_TEXT,
                "Hello,\n\n"
                        + "I would like to share the following "
                        + "feedback about FitX:\n\n"
        );

        try {

            startActivity(emailIntent);

        } catch (ActivityNotFoundException exception) {

            Toast.makeText(
                    this,
                    "No email application found on this device",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    // =====================================
    // LEGAL INFORMATION
    // =====================================

    private void setupLegalInformation() {

        findViewById(R.id.aboutTermsRow)
                .setOnClickListener(
                        view -> showTermsOfUse()
                );

        findViewById(R.id.aboutFitnessDisclaimerRow)
                .setOnClickListener(
                        view -> showFitnessDisclaimer()
                );

        findViewById(R.id.aboutLicensesRow)
                .setOnClickListener(
                        view -> openSourceLicenses()
                );

        findViewById(R.id.aboutCopyrightRow)
                .setOnClickListener(
                        view -> showCopyrightInformation()
                );
    }

    // =====================================
    // TERMS OF USE
    // =====================================

    private void showTermsOfUse() {

        showLegalDialog(

                "Terms of Use",

                "1. PURPOSE OF FITX\n\n"

                        + "FitX is an independently developed "
                        + "academic fitness application intended "
                        + "to encourage regular physical activity "
                        + "and healthy exercise habits.\n\n"

                        + "2. RESPONSIBLE USE\n\n"

                        + "Users should exercise within their "
                        + "individual physical abilities and "
                        + "maintain a safe workout environment.\n\n"

                        + "Users must not attempt to manipulate "
                        + "leaderboard rankings, interfere with "
                        + "application services or access another "
                        + "user's account without authorization.\n\n"

                        + "3. ACCOUNT RESPONSIBILITY\n\n"

                        + "Users are responsible for protecting "
                        + "their account credentials and using "
                        + "the application appropriately.\n\n"

                        + "4. DATA AND PROGRESS\n\n"

                        + "Most fitness information is stored "
                        + "locally on the device. Clearing app "
                        + "storage or uninstalling FitX may "
                        + "permanently remove locally stored "
                        + "workout progress.\n\n"

                        + "Online features depend on internet "
                        + "connectivity and the availability "
                        + "of third-party services.\n\n"

                        + "5. APPLICATION AVAILABILITY\n\n"

                        + "FitX is under active development. "
                        + "Features may change, and the application "
                        + "may contain errors or limitations.\n\n"

                        + "6. ACCOUNT DELETION\n\n"

                        + "Users can request permanent account "
                        + "deletion through Settings > Privacy "
                        + "& Data > Delete Account.\n\n"

                        + "7. CONTACT\n\n"

                        + "Questions regarding FitX may be "
                        + "directed to:\n\n"

                        + DEVELOPER_EMAIL
        );
    }

    // =====================================
    // FITNESS AND ESTIMATION DISCLAIMER
    // =====================================

    private void showFitnessDisclaimer() {

        showLegalDialog(

                "Fitness Disclaimer",

                "GENERAL FITNESS GUIDANCE\n\n"

                        + "FitX provides general exercise guidance "
                        + "and activity tracking. It is not a "
                        + "medical device and does not provide "
                        + "medical diagnosis or treatment.\n\n"

                        + "EXERCISE SAFETY\n\n"

                        + "Perform exercises according to your "
                        + "physical abilities. Ensure sufficient "
                        + "space and a safe workout environment.\n\n"

                        + "Stop exercising if you experience pain, "
                        + "dizziness, unusual discomfort or "
                        + "difficulty breathing.\n\n"

                        + "Consult a qualified healthcare "
                        + "professional when appropriate before "
                        + "starting a new exercise routine.\n\n"

                        + "AI POSE DETECTION\n\n"

                        + "Camera-based exercise detection may "
                        + "produce inaccurate results because of "
                        + "lighting conditions, camera positioning, "
                        + "body visibility or device limitations.\n\n"

                        + "Repetition counting and posture "
                        + "feedback do not guarantee correct "
                        + "or safe exercise technique.\n\n"

                        + "ACTIVITY TRACKING\n\n"

                        + "Step counts depend on the device's "
                        + "hardware sensors, permissions and "
                        + "Android background execution behaviour.\n\n"

                        + "Some physical activity may not "
                        + "be recorded.\n\n"

                        + "CALORIES AND DISTANCE\n\n"

                        + "Calorie expenditure, walking duration "
                        + "and distance are approximate estimates "
                        + "based on recorded activity and "
                        + "estimation models.\n\n"

                        + "These values are not clinical "
                        + "measurements and should not be used "
                        + "as a substitute for professional "
                        + "health assessments."
        );
    }

    // =====================================
    // OPEN SOURCE LICENSES
    // =====================================

    private void openSourceLicenses() {

        OssLicensesMenuActivity.setActivityTitle(
                "Open Source Licenses"
        );

        Intent intent = new Intent(
                this,
                OssLicensesMenuActivity.class
        );

        startActivity(intent);
    }

    // =====================================
    // COPYRIGHT AND CREDITS
    // =====================================

    private void showCopyrightInformation() {

        showLegalDialog(

                "Copyright & Credits",

                "FITX\n\n"

                        + "\u00A9 2026 Ridvan AC\n\n"

                        + "Original FitX application design "
                        + "and implementation.\n\n"

                        + "Developed as a BSc Computer Science "
                        + "(Honours) academic project.\n\n"

                        + "THIRD-PARTY TECHNOLOGIES\n\n"

                        + "FitX uses technologies and libraries "
                        + "provided by Google, the Android "
                        + "Open Source Project and other "
                        + "open-source contributors.\n\n"

                        + "These include:\n\n"

                        + "\u2022 Android SDK and AndroidX\n"
                        + "\u2022 CameraX\n"
                        + "\u2022 MediaPipe Tasks Vision\n"
                        + "\u2022 MediaPipe Pose Landmarker Lite\n"
                        + "\u2022 Material Components\n"
                        + "\u2022 Firebase Authentication\n"
                        + "\u2022 Cloud Firestore\n"
                        + "\u2022 Android Credential Manager\n"
                        + "\u2022 Google Identity services\n\n"

                        + "MediaPipe is distributed under the "
                        + "Apache License, Version 2.0.\n\n"

                        + "Third-party components remain subject "
                        + "to their respective copyright notices, "
                        + "licenses and applicable service terms.\n\n"

                        + "See Open Source Licenses for "
                        + "automatically collected dependency "
                        + "license information.\n\n"

                        + "FitX is an independent project and "
                        + "is not endorsed by or affiliated "
                        + "with Google."
        );
    }

    // =====================================
    // DESIGN 3 LEGAL DIALOG
    // =====================================

    private void showLegalDialog(
            String title,
            String message) {

        AlertDialog dialog =
                new AlertDialog.Builder(
                        this,
                        R.style.FitXPhotoDialogTheme
                )

                        .setTitle(title)

                        .setMessage(message)

                        .setPositiveButton(
                                "Close",
                                null
                        )

                        .create();

        dialog.show();

        dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
        ).setTextColor(

                ContextCompat.getColor(
                        this,
                        R.color.fitx_green
                )
        );
    }

    // =====================================
    // SYSTEM WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(

                findViewById(R.id.aboutRoot),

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