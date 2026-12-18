package com.abhaysaklani.panel;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    private KeyManager keyManager;
    private HardwareTelemetry telemetry;

    private LinearLayout layoutAuthGate;
    private LinearLayout layoutVipDashboard;

    private EditText etActivationKey;
    private TextView tvAuthStatus;
    private TextView tvDeviceHardware;
    private TextView tvActiveSessionKey;
    private TextView tvOverlayPermissionStatus;

    private final ActivityResultLauncher<Intent> overlayPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                updatePermissionStatusUI();
                if (Settings.canDrawOverlays(this)) {
                    launchFloatingOverlayService();
                } else {
                    Toast.makeText(this, "Overlay permission is required for the floating badge.", Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                checkOverlayAndStartService();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        keyManager = new KeyManager(this);
        telemetry = new HardwareTelemetry(this);

        bindViews();
        setupListeners();
        refreshSessionState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionStatusUI();
    }

    private void bindViews() {
        layoutAuthGate = findViewById(R.id.layout_auth_gate);
        layoutVipDashboard = findViewById(R.id.layout_vip_dashboard);

        etActivationKey = findViewById(R.id.et_activation_key);
        tvAuthStatus = findViewById(R.id.tv_auth_status);
        tvDeviceHardware = findViewById(R.id.tv_device_hardware);
        tvActiveSessionKey = findViewById(R.id.tv_active_session_key);
        tvOverlayPermissionStatus = findViewById(R.id.tv_overlay_permission_status);

        tvDeviceHardware.setText("TARGET: " + telemetry.getDeviceHardwareSummary());
    }

    private void setupListeners() {
        Button btnActivateKey = findViewById(R.id.btn_activate_key);
        Button btnGetKey = findViewById(R.id.btn_get_key);
        Button btnLaunchOverlay = findViewById(R.id.btn_launch_overlay);
        Button btnStopOverlay = findViewById(R.id.btn_stop_overlay);
        Button btnLogoutReset = findViewById(R.id.btn_logout_reset);

        etActivationKey.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tvAuthStatus.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnGetKey.setOnClickListener(v -> {
            String validLocalKey = keyManager.generateDemoKeyForUser();
            etActivationKey.setText(validLocalKey);
            etActivationKey.setSelection(validLocalKey.length());
            showAuthFeedback(true, "Generated VIP key for Abhay Saklani FF Panel. Tap VERIFY & UNLOCK.");
        });

        btnActivateKey.setOnClickListener(v -> {
            String input = etActivationKey.getText().toString();
            KeyManager.ValidationResult result = keyManager.validateAndSaveKey(input);
            showAuthFeedback(result.isValid, result.message);

            if (result.isValid) {
                refreshSessionState();
            }
        });

        btnLaunchOverlay.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            } else {
                checkOverlayAndStartService();
            }
        });

        btnStopOverlay.setOnClickListener(v -> {
            stopService(new Intent(this, OverlayService.class));
            Toast.makeText(this, "Floating Overlay stopped.", Toast.LENGTH_SHORT).show();
        });

        btnLogoutReset.setOnClickListener(v -> {
            stopService(new Intent(this, OverlayService.class));
            keyManager.logoutAndReset();
            etActivationKey.setText("");
            tvAuthStatus.setVisibility(View.GONE);
            refreshSessionState();
            Toast.makeText(this, "VIP session cleared & locked.", Toast.LENGTH_SHORT).show();
        });
    }

    private void showAuthFeedback(boolean isSuccess, String message) {
        tvAuthStatus.setVisibility(View.VISIBLE);
        tvAuthStatus.setText(message);
        tvAuthStatus.setTextColor(ContextCompat.getColor(
                this,
                isSuccess ? android.R.color.holo_green_light : android.R.color.holo_red_light
        ));
    }

    private void refreshSessionState() {
        boolean authenticated = keyManager.isAuthenticated();
        if (authenticated) {
            layoutAuthGate.setVisibility(View.GONE);
            layoutVipDashboard.setVisibility(View.VISIBLE);
            tvActiveSessionKey.setText("SESSION TOKEN: " + keyManager.getSavedKeyMasked());
            updatePermissionStatusUI();
        } else {
            layoutAuthGate.setVisibility(View.VISIBLE);
            layoutVipDashboard.setVisibility(View.GONE);
        }
    }

    private void updatePermissionStatusUI() {
        if (tvOverlayPermissionStatus == null) return;
        boolean canDraw = Settings.canDrawOverlays(this);
        tvOverlayPermissionStatus.setText(canDraw
                ? "OVERLAY PERMISSION: GRANTED"
                : "OVERLAY PERMISSION: REQUIRED (TAP LAUNCH TO GRANT)");
        tvOverlayPermissionStatus.setTextColor(ContextCompat.getColor(
                this,
                canDraw ? android.R.color.holo_green_light : android.R.color.holo_orange_light
        ));
    }

    private void checkOverlayAndStartService() {
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            overlayPermissionLauncher.launch(intent);
        } else {
            launchFloatingOverlayService();
        }
    }

    private void launchFloatingOverlayService() {
        Intent serviceIntent = new Intent(this, OverlayService.class);
        startForegroundService(serviceIntent);
        Toast.makeText(this, "Abhay Saklani FF Panel Active", Toast.LENGTH_SHORT).show();
    }
}
