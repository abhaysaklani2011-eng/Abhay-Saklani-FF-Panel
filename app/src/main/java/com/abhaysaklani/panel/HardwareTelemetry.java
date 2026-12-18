package com.abhaysaklani.panel;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Build;
import android.view.Choreographer;

import java.util.Locale;

public class HardwareTelemetry {

    private final Context context;
    private final ActivityManager activityManager;
    private final AudioManager audioManager;

    private long lastRxBytes = 0;
    private long lastNetTimeMs = 0;

    private int frameCount = 0;
    private long lastFpsTimestampNs = 0;
    private int currentOverlayFps = 0;
    private boolean isMonitoringFps = false;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!isMonitoringFps) return;

            if (lastFpsTimestampNs == 0) {
                lastFpsTimestampNs = frameTimeNanos;
            }
            frameCount++;
            long elapsedNs = frameTimeNanos - lastFpsTimestampNs;

            if (elapsedNs >= 1_000_000_000L) {
                currentOverlayFps = Math.round((frameCount * 1_000_000_000f) / elapsedNs);
                frameCount = 0;
                lastFpsTimestampNs = frameTimeNanos;
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public HardwareTelemetry(Context context) {
        this.context = context.getApplicationContext();
        this.activityManager = (ActivityManager) this.context.getSystemService(Context.ACTIVITY_SERVICE);
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        this.lastRxBytes = TrafficStats.getTotalRxBytes();
        this.lastNetTimeMs = System.currentTimeMillis();
    }

    public void startFrameTracking() {
        if (!isMonitoringFps) {
            isMonitoringFps = true;
            frameCount = 0;
            lastFpsTimestampNs = 0;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        }
    }

    public void stopFrameTracking() {
        isMonitoringFps = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
    }

    public int getRealCompositorFps() {
        return currentOverlayFps;
    }

    public String getDeviceHardwareSummary() {
        return Build.MANUFACTURER.toUpperCase(Locale.US) + " " + Build.MODEL + " (API " + Build.VERSION.SDK_INT + ")";
    }

    public RamStats getRealRamStats() {
        ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
        if (activityManager != null) {
            activityManager.getMemoryInfo(memInfo);
        }
        long totalMb = memInfo.totalMem / (1024 * 1024);
        long availMb = memInfo.availMem / (1024 * 1024);
        long usedMb = totalMb - availMb;
        int percentUsed = totalMb > 0 ? (int) ((usedMb * 100) / totalMb) : 0;
        return new RamStats(usedMb, totalMb, percentUsed, memInfo.lowMemory);
    }

    public BatteryStats getRealBatteryStats() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, filter);
        if (batteryStatus == null) {
            return new BatteryStats(0, 0.0f);
        }
        int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int tempTenths = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);

        int pct = (level >= 0 && scale > 0) ? (level * 100) / scale : 0;
        float tempCelsius = tempTenths / 10.0f;
        return new BatteryStats(pct, tempCelsius);
    }

    public String getRealDownlinkSpeed() {
        long currentRx = TrafficStats.getTotalRxBytes();
        long currentTime = System.currentTimeMillis();
        if (currentRx == TrafficStats.UNSUPPORTED || lastRxBytes == TrafficStats.UNSUPPORTED) {
            return "N/A";
        }
        long timeDeltaMs = currentTime - lastNetTimeMs;
        if (timeDeltaMs <= 0) return "0 KB/s";

        long bytesDelta = Math.max(0, currentRx - lastRxBytes);
        double kbPerSec = (bytesDelta / 1024.0) / (timeDeltaMs / 1000.0);

        lastRxBytes = currentRx;
        lastNetTimeMs = currentTime;

        if (kbPerSec >= 1024) {
            return String.format(Locale.US, "%.1f MB/s", kbPerSec / 1024.0);
        }
        return String.format(Locale.US, "%.0f KB/s", kbPerSec);
    }

    public void trimBackgroundMemory() {
        System.gc();
        Runtime.getRuntime().runFinalization();
    }

    public int getMaxMediaVolume() {
        return audioManager != null ? audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 15;
    }

    public int getCurrentMediaVolume() {
        return audioManager != null ? audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;
    }

    public void setMediaVolume(int volume) {
        if (audioManager != null) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0);
        }
    }

    public static class RamStats {
        public final long usedMb;
        public final long totalMb;
        public final int percentUsed;
        public final boolean lowMemory;

        public RamStats(long usedMb, long totalMb, int percentUsed, boolean lowMemory) {
            this.usedMb = usedMb;
            this.totalMb = totalMb;
            this.percentUsed = percentUsed;
            this.lowMemory = lowMemory;
        }
    }

    public static class BatteryStats {
        public final int percentage;
        public final float tempCelsius;

        public BatteryStats(int percentage, float tempCelsius) {
            this.percentage = percentage;
            this.tempCelsius = tempCelsius;
        }
    }
}
