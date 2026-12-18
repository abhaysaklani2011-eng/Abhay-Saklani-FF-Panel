package com.abhaysaklani.panel;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.NotificationCompat;

import java.util.Locale;

public class OverlayService extends Service {

    private static final String CHANNEL_ID = "abhay_saklani_ff_channel";
    private static final int NOTIFICATION_ID = 3771;

    private WindowManager windowManager;
    private WindowManager.LayoutParams layoutParams;
    private View rootOverlayView;

    private View badgeContainer;
    private LinearLayout panelContainer;

    private TextView tvFpsValue;
    private TextView tvRamValue;
    private TextView tvTempValue;
    private TextView tvNetValue;
    private SeekBar seekMediaVolume;
    private SwitchCompat switchKeepScreenOn;
    private SwitchCompat switchRealTimeTelemetry;

    private HardwareTelemetry telemetry;
    private KeyManager keyManager;
    private final Handler telemetryHandler = new Handler(Looper.getMainLooper());
    private boolean isExpanded = false;
    private boolean isTelemetryRunning = true;

    private final Runnable telemetryRunnable = new Runnable() {
        @Override
        public void run() {
            if (isTelemetryRunning && isExpanded) {
                updateRealTelemetryUI();
            }
            telemetryHandler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        keyManager = new KeyManager(this);

        if (!keyManager.isAuthenticated() || !Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }

        telemetry = new HardwareTelemetry(this);
        startForegroundNotification();
        initOverlayWindow();
        telemetry.startFrameTracking();
        telemetryHandler.post(telemetryRunnable);
    }

    private void startForegroundNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Abhay Saklani FF Panel Engine",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps the Abhay Saklani FF Panel overlay active.");
            manager.createNotificationChannel(channel);
        }

        Intent openAppIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openAppIntent, PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Abhay Saklani FF Panel Active")
                .setContentText("Tap to manage VIP session & overlay controls")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void initOverlayWindow() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        LayoutInflater inflater = LayoutInflater.from(this);
        rootOverlayView = inflater.inflate(R.layout.layout_floating_overlay, null);

        layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );

        layoutParams.gravity = Gravity.TOP | Gravity.START;
        layoutParams.x = 40;
        layoutParams.y = 260;

        bindOverlayViews();
        setupBadgeTouchPhysics();
        setupPanelControls();

        windowManager.addView(rootOverlayView, layoutParams);
    }

    private void bindOverlayViews() {
        badgeContainer = rootOverlayView.findViewById(R.id.badge_as_container);
        panelContainer = rootOverlayView.findViewById(R.id.panel_expanded_container);

        tvFpsValue = rootOverlayView.findViewById(R.id.tv_overlay_fps);
        tvRamValue = rootOverlayView.findViewById(R.id.tv_overlay_ram);
        tvTempValue = rootOverlayView.findViewById(R.id.tv_overlay_temp);
        tvNetValue = rootOverlayView.findViewById(R.id.tv_overlay_net);

        seekMediaVolume = rootOverlayView.findViewById(R.id.seek_overlay_volume);
        switchKeepScreenOn = rootOverlayView.findViewById(R.id.switch_keep_screen_on);
        switchRealTimeTelemetry = rootOverlayView.findViewById(R.id.switch_realtime_telemetry);
    }

    private void setupBadgeTouchPhysics() {
        badgeContainer.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long touchDownTime;
            private static final int CLICK_DRAG_TOLERANCE = 12;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        touchDownTime = System.currentTimeMillis();
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int deltaX = (int) (event.getRawX() - initialTouchX);
                        int deltaY = (int) (event.getRawY() - initialTouchY);
                        layoutParams.x = initialX + deltaX;
                        layoutParams.y = initialY + deltaY;
                        windowManager.updateViewLayout(rootOverlayView, layoutParams);
                        return true;

                    case MotionEvent.ACTION_UP:
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(90).start();
                        float diffX = Math.abs(event.getRawX() - initialTouchX);
                        float diffY = Math.abs(event.getRawY() - initialTouchY);
                        long pressDuration = System.currentTimeMillis() - touchDownTime;

                        if (diffX < CLICK_DRAG_TOLERANCE && diffY < CLICK_DRAG_TOLERANCE && pressDuration < 300) {
                            v.performClick();
                            expandPanel();
                        } else {
                            snapBadgeToScreenEdge();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void snapBadgeToScreenEdge() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int screenWidth = metrics.widthPixels;
        int viewWidth = rootOverlayView.getWidth();

        int targetX = (layoutParams.x + (viewWidth / 2) < screenWidth / 2)
                ? 24
                : Math.max(24, screenWidth - viewWidth - 24);

        ValueAnimator animator = ValueAnimator.ofInt(layoutParams.x, targetX);
        animator.setDuration(220);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            if (rootOverlayView != null && rootOverlayView.isAttachedToWindow()) {
                layoutParams.x = (int) animation.getAnimatedValue();
                windowManager.updateViewLayout(rootOverlayView, layoutParams);
            }
        });
        animator.start();
    }

    private void setupPanelControls() {
        ImageButton btnCollapse = rootOverlayView.findViewById(R.id.btn_collapse_panel);
        ImageButton btnCloseService = rootOverlayView.findViewById(R.id.btn_close_overlay);
        Button btnTrimMemory = rootOverlayView.findViewById(R.id.btn_trim_memory);
        Button btnOpenSystemDisplay = rootOverlayView.findViewById(R.id.btn_open_display_settings);

        btnCollapse.setOnClickListener(v -> collapsePanel());

        btnCloseService.setOnClickListener(v -> {
            Toast.makeText(this, "Abhay Saklani FF Panel Stopped", Toast.LENGTH_SHORT).show();
            stopSelf();
        });

        seekMediaVolume.setMax(telemetry.getMaxMediaVolume());
        seekMediaVolume.setProgress(telemetry.getCurrentMediaVolume());
        seekMediaVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
