package com.officehelp.staff;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class RemoteAccessibilityService extends AccessibilityService {
    private static RemoteAccessibilityService instance;
    private MqttClientHelper mqtt;
    private String deviceId;

    public static boolean isRunning() {
        return instance != null;
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        deviceId = DeviceIdentity.getOrCreateId(this);

        mqtt = new MqttClientHelper();
        String cmdTopic = "officehelp/devices/" + deviceId + "/cmd";
        String presenceTopic = "officehelp/devices/" + deviceId + "/status";
        String payload = "ONLINE|" + deviceId + "|" + DeviceIdentity.getLabel(this);

        mqtt.startLoop("staff_" + deviceId, cmdTopic, presenceTopic, payload, new MqttClientHelper.Listener() {
            @Override
            public void onConnected(String brokerUrl) {}

            @Override
            public void onCommand(String cmd) {
                handleCommand(cmd);
            }

            @Override
            public void onDisconnected() {}
        });
    }

    private Float parseNormalized(String raw) {
        if (raw == null) return null;
        try {
            float v = Float.parseFloat(raw.trim());
            if (Float.isNaN(v) || Float.isInfinite(v)) return null;
            if (v < 0f) v = 0f;
            if (v > 1f) v = 1f;
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private float clampPixel(float val, int max) {
        if (max <= 1) return 0f;
        if (val < 0f) return 0f;
        if (val >= max) return max - 1f;
        return val;
    }

    private void handleCommand(String cmd) {
        if (cmd == null) return;
        String trimmed = cmd.trim();
        if (trimmed.isEmpty()) return;

        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            if (dm == null || dm.widthPixels <= 0 || dm.heightPixels <= 0) return;
            int w = dm.widthPixels;
            int h = dm.heightPixels;

            if (trimmed.startsWith("TAP:")) {
                String[] parts = trimmed.substring(4).split(",");
                if (parts.length != 2) return;
                Float xn = parseNormalized(parts[0]);
                Float yn = parseNormalized(parts[1]);
                if (xn == null || yn == null) return;
                performTap(clampPixel(xn * w, w), clampPixel(yn * h, h));
            } else if (trimmed.startsWith("SWIPE:")) {
                String[] parts = trimmed.substring(6).split(",");
                if (parts.length != 4) return;
                Float x1n = parseNormalized(parts[0]);
                Float y1n = parseNormalized(parts[1]);
                Float x2n = parseNormalized(parts[2]);
                Float y2n = parseNormalized(parts[3]);
                if (x1n == null || y1n == null || x2n == null || y2n == null) return;
                performSwipe(
                    clampPixel(x1n * w, w),
                    clampPixel(y1n * h, h),
                    clampPixel(x2n * w, w),
                    clampPixel(y2n * h, h)
                );
            } else if (trimmed.startsWith("TYPE:")) {
                String text = trimmed.substring(5);
                performType(text);
            }
        } catch (Exception ignored) {}
    }

    private void performTap(float x, float y) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        try {
            Path p = new Path();
            p.moveTo(x, y);
            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 80);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(stroke);
            dispatchGesture(builder.build(), null, null);
        } catch (Exception ignored) {}
    }

    private void performSwipe(float x1, float y1, float x2, float y2) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        try {
            Path p = new Path();
            p.moveTo(x1, y1);
            p.lineTo(x2, y2);
            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 250);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(stroke);
            dispatchGesture(builder.build(), null, null);
        } catch (Exception ignored) {}
    }

    private void performType(String text) {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return;
            AccessibilityNodeInfo focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focus != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        if (mqtt != null) mqtt.stop();
        return super.onUnbind(intent);
    }
}
