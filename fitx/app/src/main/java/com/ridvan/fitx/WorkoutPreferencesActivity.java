
package com.ridvan.fitx;

import android.os.Bundle;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class WorkoutPreferencesActivity
        extends AppCompatActivity {

    private RadioGroup restRadioGroup;
    private TextView restSelectionSummary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        setContentView(
                R.layout.activity_workout_preferences
        );

        restRadioGroup =
                findViewById(R.id.restRadioGroup);

        restSelectionSummary =
                findViewById(R.id.restSelectionSummary);

        findViewById(R.id.preferencesBackButton)
                .setOnClickListener(view -> finish());

        setupRestSetting();
        setupWindowInsets();
    }

    // =====================================
    // REST DURATION
    // =====================================

    private void setupRestSetting() {

        int savedSeconds =
                FitXPreferences.getRestDurationSeconds(this);

        restRadioGroup.check(
                getRestRadioId(savedSeconds)
        );

        updateRestSummary(savedSeconds);

        restRadioGroup.setOnCheckedChangeListener(
                (group, checkedId) -> {

                    int seconds =
                            getRestSeconds(checkedId);

                    if (seconds == -1) {
                        return;
                    }

                    FitXPreferences.setRestDurationSeconds(
                            this,
                            seconds
                    );

                    updateRestSummary(seconds);
                }
        );
    }

    private int getRestRadioId(int seconds) {

        switch (seconds) {

            case 15:
                return R.id.radioRest15;

            case 30:
                return R.id.radioRest30;

            case 45:
                return R.id.radioRest45;

            case 60:
                return R.id.radioRest60;

            case 20:
            default:
                return R.id.radioRest20;
        }
    }

    private int getRestSeconds(int checkedId) {

        if (checkedId == R.id.radioRest15) {
            return 15;
        }

        if (checkedId == R.id.radioRest20) {
            return 20;
        }

        if (checkedId == R.id.radioRest30) {
            return 30;
        }

        if (checkedId == R.id.radioRest45) {
            return 45;
        }

        if (checkedId == R.id.radioRest60) {
            return 60;
        }

        return -1;
    }

    private void updateRestSummary(int seconds) {

        restSelectionSummary.setText(
                "Selected: " + seconds + " seconds"
        );
    }

    // =====================================
    // WINDOW INSETS
    // =====================================

    private void setupWindowInsets() {

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.preferencesRoot),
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
