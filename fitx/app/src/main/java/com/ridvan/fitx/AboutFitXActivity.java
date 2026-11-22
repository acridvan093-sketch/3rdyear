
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
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class AboutFitXActivity extends AppCompatActivity {

    // =====================================
    // DEVELOPER CONTACT
    // =====================================

    // Add your actual developer email here.
    // Example format: "youraddress@gmail.com"
    // Leave empty until the email is ready.

    private static final String DEVELOPER_EMAIL = "acridvan094@gmail.com";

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
        setupWindowInsets();
    }

    // =====================================
    // DISPLAY CURRENT APP VERSION
    // =====================================

    private void setupAppVersion() {

        String versionName = "1.0";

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

            // Use fallback version text if unavailable.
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

            // Hide the email action until
            // a real address has been added.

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
