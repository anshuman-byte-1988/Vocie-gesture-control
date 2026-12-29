package com.example.voicegesture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class ControlAccessibilityService extends AccessibilityService {

    // The app uses this to reach the running service
    public static volatile ControlAccessibilityService instance = null;

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    private int screenWidth() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        return m.widthPixels;
    }

    private int screenHeight() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        return m.heightPixels;
    }

    private void swipe(float x1, float y1, float x2, float y2) {
        Path path = new Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 300);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    public void tapAt(float x, float y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 60);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    public void tapCenter() {
        tapAt(screenWidth() / 2f, screenHeight() / 2f);
    }

    // Finger moves up, so the page moves down
    public void scrollDown() {
        float w = screenWidth();
        float h = screenHeight();
        swipe(w / 2f, h * 0.7f, w / 2f, h * 0.3f);
    }

    public void scrollUp() {
        float w = screenWidth();
        float h = screenHeight();
        swipe(w / 2f, h * 0.3f, w / 2f, h * 0.7f);
    }

    public void swipeLeft() {
        float w = screenWidth();
        float h = screenHeight();
        swipe(w * 0.8f, h / 2f, w * 0.2f, h / 2f);
    }

    public void swipeRight() {
        float w = screenWidth();
        float h = screenHeight();
        swipe(w * 0.2f, h / 2f, w * 0.8f, h / 2f);
    }

    public void goBack() {
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public void goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public void openRecents() {
        performGlobalAction(GLOBAL_ACTION_RECENTS);
    }

    public void openNotifications() {
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }

    // Finds an item on screen by its text and taps it. Returns false if nothing matches.
    public boolean clickByText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(text);
        if (matches == null) return false;

        for (AccessibilityNodeInfo node : matches) {
            AccessibilityNodeInfo n = node;
            while (n != null && !n.isClickable()) {
                n = n.getParent();
            }
            if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true;
            }
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            if (!r.isEmpty()) {
                tapAt(r.exactCenterX(), r.exactCenterY());
                return true;
            }
        }
        return false;
    }
}
