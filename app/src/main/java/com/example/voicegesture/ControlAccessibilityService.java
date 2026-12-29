package com.example.voicegesture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

public class ControlAccessibilityService extends AccessibilityService {

    public static volatile ControlAccessibilityService instance = null;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private GestureDescription.StrokeDescription activeHoldStroke = null;
    private boolean holdingDrag = false;
    private boolean dragMoved = false;
    private long holdStartUptime = 0;
    private float holdAnchorX = 0f;
    private float holdAnchorY = 0f;
    private float lastDispatchedX = 0f;
    private float lastDispatchedY = 0f;
    private float targetHoldX = 0f;
    private float targetHoldY = 0f;

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cancelHoldDrag();
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
        cancelHoldDrag();
    }

    public int screenWidth() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        return m.widthPixels;
    }

    public int screenHeight() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        return m.heightPixels;
    }

    private float clampX(float x) {
        return Math.max(1f, Math.min(screenWidth() - 2f, x));
    }

    private float clampY(float y) {
        return Math.max(1f, Math.min(screenHeight() - 2f, y));
    }

    private void swipe(float x1, float y1, float x2, float y2) {
        Path path = new Path();
        path.moveTo(clampX(x1), clampY(y1));
        path.lineTo(clampX(x2), clampY(y2));
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 300);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    public void tapAt(float x, float y) {
        Path path = new Path();
        path.moveTo(clampX(x), clampY(y));
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 60);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    public void longPressAt(float x, float y) {
        Path path = new Path();
        path.moveTo(clampX(x), clampY(y));
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 650);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    public void beginHoldDrag(float x, float y) {
        mainHandler.post(() -> {
            cancelHoldDrag();
            float cx = clampX(x);
            float cy = clampY(y);
            holdingDrag = true;
            dragMoved = false;
            holdStartUptime = SystemClock.uptimeMillis();
            holdAnchorX = cx;
            holdAnchorY = cy;
            lastDispatchedX = cx;
            lastDispatchedY = cy;
            targetHoldX = cx;
            targetHoldY = cy;

            Path path = new Path();
            path.moveTo(cx, cy);
            activeHoldStroke = new GestureDescription.StrokeDescription(path, 0, 120, true);
            dispatchContinuedStroke(activeHoldStroke);
        });
    }

    public void updateHoldDrag(float x, float y) {
        mainHandler.post(() -> {
            if (!holdingDrag) return;
            float cx = clampX(x);
            float cy = clampY(y);
            targetHoldX = cx;
            targetHoldY = cy;
            if (Math.hypot(cx - holdAnchorX, cy - holdAnchorY) > 22f) {
                dragMoved = true;
            }
        });
    }

    public void endHoldDrag() {
        mainHandler.post(() -> holdingDrag = false);
    }

    private void cancelHoldDrag() {
        holdingDrag = false;
        activeHoldStroke = null;
    }

    private void dispatchContinuedStroke(GestureDescription.StrokeDescription stroke) {
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                if (activeHoldStroke == null) return;

                float nx = clampX(targetHoldX);
                float ny = clampY(targetHoldY);
                long elapsed = SystemClock.uptimeMillis() - holdStartUptime;

                boolean keepHolding = holdingDrag || (!dragMoved && elapsed < 650);

                Path seg = new Path();
                seg.moveTo(lastDispatchedX, lastDispatchedY);
                if (Math.abs(nx - lastDispatchedX) > 0.5f || Math.abs(ny - lastDispatchedY) > 0.5f) {
                    seg.lineTo(nx, ny);
                }
                lastDispatchedX = nx;
                lastDispatchedY = ny;

                long segDuration = keepHolding ? 80 : 40;
                GestureDescription.StrokeDescription next =
                        activeHoldStroke.continueStroke(seg, 0, segDuration, keepHolding);
                if (keepHolding) {
                    activeHoldStroke = next;
                    dispatchContinuedStroke(next);
                } else {
                    activeHoldStroke = null;
                    dispatchGesture(new GestureDescription.Builder().addStroke(next).build(), null, null);
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                activeHoldStroke = null;
                holdingDrag = false;
            }
        }, mainHandler);

        if (!accepted) {
            activeHoldStroke = null;
            holdingDrag = false;
        }
    }

    public void tapCenter() {
        tapAt(screenWidth() / 2f, screenHeight() / 2f);
    }

    public void scrollDown() {
        float w = screenWidth();
        float h = screenHeight();
        swipe(w / 2f, h * 0.72f, w / 2f, h * 0.28f);
    }

    public void scrollUp() {
        float w = screenWidth();
        float h = screenHeight();
        swipe(w / 2f, h * 0.28f, w / 2f, h * 0.72f);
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

    public String getForegroundPackageName() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null) {
            return root.getPackageName().toString();
        }
        return "";
    }

    private AccessibilityNodeInfo findEditableNode(boolean requireFocus) {
        AccessibilityNodeInfo focused = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused != null && focused.isEditable()) {
            return focused;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            AccessibilityNodeInfo match = searchEditableRecursive(root, requireFocus);
            if (match != null) return match;
        }

        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (AccessibilityWindowInfo win : windows) {
                if (win.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo winRoot = win.getRoot();
                if (winRoot == null) continue;
                AccessibilityNodeInfo match = searchEditableRecursive(winRoot, requireFocus);
                if (match != null) return match;
            }
        }
        return null;
    }

    private AccessibilityNodeInfo searchEditableRecursive(AccessibilityNodeInfo node, boolean requireFocus) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser() && (!requireFocus || node.isFocused())) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = searchEditableRecursive(child, requireFocus);
            if (found != null) return found;
        }
        return null;
    }

    public boolean typeIntoFocusedField(String text, boolean append) {
        AccessibilityNodeInfo target = findEditableNode(true);
        if (target == null) {
            target = findEditableNode(false);
            if (target != null) {
                target.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }
        if (target == null) return false;

        String finalText = text;
        if (append) {
            CharSequence existing = target.getText();
            boolean showingHint = target.isShowingHintText();
            if (existing != null && !showingHint) {
                String current = existing.toString();
                if (!current.isEmpty()) {
                    finalText = current.endsWith(" ") ? current + text : current + " " + text;
                }
            }
        }

        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, finalText);
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    public boolean clearFocusedField() {
        AccessibilityNodeInfo target = findEditableNode(true);
        if (target == null) target = findEditableNode(false);
        if (target == null) return false;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    public boolean submitFocusedInput() {
        AccessibilityNodeInfo target = findEditableNode(true);
        if (target == null) target = findEditableNode(false);

        if (target != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) {
                return true;
            }
        }
        String[] submitLabels = {"Send", "Search", "Go", "Submit", "भेजें", "खोजें"};
        for (String label : submitLabels) {
            if (clickByText(label)) return true;
        }
        return false;
    }

    public boolean clickByText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(text);
        if (matches != null) {
            for (AccessibilityNodeInfo node : matches) {
                if (clickNodeOrParent(node)) return true;
            }
        }

        AccessibilityNodeInfo descMatch = findByContentDesc(root, text.toLowerCase());
        return descMatch != null && clickNodeOrParent(descMatch);
    }

    private AccessibilityNodeInfo findByContentDesc(AccessibilityNodeInfo node, String queryLower) {
        if (node == null) return null;
        CharSequence desc = node.getContentDescription();
        if (desc != null && desc.toString().toLowerCase().contains(queryLower)) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findByContentDesc(node.getChild(i), queryLower);
            if (found != null) return found;
        }
        return null;
    }

    private boolean clickNodeOrParent(AccessibilityNodeInfo node) {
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
        return false;
    }
}
