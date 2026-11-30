package com.example.kursach;

import android.os.Bundle;
import android.view.View;
import android.widget.ViewFlipper;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class EmployerRegistrationActivity extends AppCompatActivity {
    private static final String CURRENT_STEP = "current_step";
    private static final int PHONE = 0;
    private static final int CODE = 1;
    private static final int TASKS = 2;

    private ViewFlipper screens;
    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            showStep(screens.getDisplayedChild() - 1);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employer_registration);
        screens = findViewById(R.id.employerScreens);
        getOnBackPressedDispatcher().addCallback(this, backCallback);

        ViewCompat.setOnApplyWindowInsetsListener(screens, (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });

        findViewById(R.id.employerClose).setOnClickListener(view -> finish());
        findViewById(R.id.employerSpecialistLogin).setOnClickListener(view -> finish());
        findViewById(R.id.employerPhoneNext).setOnClickListener(view -> {
            showStep(CODE);
            View firstDigit = findViewById(R.id.employerCodeFirst);
            if (firstDigit.requestFocus()) {
                WindowCompat.getInsetsController(getWindow(), firstDigit).show(WindowInsetsCompat.Type.ime());
            }
        });
        findViewById(R.id.employerCodeBack).setOnClickListener(view -> showStep(PHONE));
        findViewById(R.id.employerCodeNext).setOnClickListener(view -> showStep(TASKS));

        showStep(savedInstanceState == null ? PHONE : savedInstanceState.getInt(CURRENT_STEP, PHONE));
    }

    private void showStep(int step) {
        View focused = getCurrentFocus();
        if (focused != null && step != CODE) {
            WindowCompat.getInsetsController(getWindow(), focused).hide(WindowInsetsCompat.Type.ime());
            focused.clearFocus();
        }
        screens.setDisplayedChild(step);
        backCallback.setEnabled(step != PHONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(CURRENT_STEP, screens.getDisplayedChild());
    }
}
