package com.example.voicegesture;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult;

import java.util.List;

/**
 * Classifies MediaPipe hand landmarks into virtual mouse & control events:
 * - Pinch + Move: Smooth virtual cursor movement
 * - Double Pinch: Left Click (single tap at cursor)
 * - Punch / Closed Fist: Right Click (long press)
 * - Punch / Closed Fist + Move: Hold Right Click & drag/move cursor
 * - Open Palm (held): Pause / Resume
 */
public class GestureRecognizer {

    public enum EventType {
        NONE,
        PINCH_MOVE,
        DOUBLE_PINCH,
        FIST_START,
        FIST_MOVE,
        FIST_END,
        PALM_TOGGLE
    }

    public static class GestureEvent {
        public final EventType type;
        public final float dx;
        public final float dy;

        public GestureEvent(EventType type, float dx, float dy) {
            this.type = type;
            this.dx = dx;
            this.dy = dy;
        }
    }

    private final HandLandmarker landmarker;

    private boolean pinching = false;
    private long pinchStartTime = 0;
    private float pinchStartX = 0f;
    private float pinchStartY = 0f;
    private float lastPinchX = 0f;
    private float lastPinchY = 0f;
    private boolean pinchMoved = false;
    private long lastQuickPinchReleaseTime = 0;

    private boolean fistActive = false;
    private int fistConfirmFrames = 0;
    private float lastFistX = 0f;
    private float lastFistY = 0f;

    private int palmConfirmFrames = 0;
    private long palmCooldownUntil = 0;

    public GestureRecognizer(Context context) {
        HandLandmarker.HandLandmarkerOptions options =
                HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder()
                                .setModelAssetPath("hand_landmarker.task").build())
                        .setRunningMode(RunningMode.IMAGE)
                        .setNumHands(1)
                        .build();
        landmarker = HandLandmarker.createFromOptions(context, options);
    }

    private double dist(List<NormalizedLandmark> p, int a, int b, float w, float h) {
        double dx = (p.get(a).x() - p.get(b).x()) * w;
        double dy = (p.get(a).y() - p.get(b).y()) * h;
        return Math.hypot(dx, dy);
    }

    private boolean isFingerExtended(List<NormalizedLandmark> p, int tip, float w, float h) {
        return dist(p, 0, tip, w, h) > dist(p, 0, tip - 2, w, h) * 1.15;
    }

    private boolean isFingerCurled(List<NormalizedLandmark> p, int tip, float w, float h) {
        return dist(p, 0, tip, w, h) < dist(p, 0, tip - 2, w, h) * 1.08;
    }

    private boolean isClosedFist(List<NormalizedLandmark> p, float w, float h, double palmSize) {
        boolean fourCurled = isFingerCurled(p, 8, w, h)
                && isFingerCurled(p, 12, w, h)
                && isFingerCurled(p, 16, w, h)
                && isFingerCurled(p, 20, w, h);
        boolean thumbTucked = dist(p, 4, 5, w, h) < palmSize * 0.72
                || dist(p, 4, 10, w, h) < palmSize * 0.75;
        return fourCurled && thumbTucked;
    }

    private boolean isPinch(List<NormalizedLandmark> p, float w, float h, double palmSize) {
        double thumbIndexDist = dist(p, 4, 8, w, h);
        boolean tipsClose = thumbIndexDist < palmSize * 0.36;
        boolean notFist = isFingerExtended(p, 12, w, h)
                || isFingerExtended(p, 16, w, h)
                || isFingerExtended(p, 20, w, h)
                || dist(p, 0, 8, w, h) > palmSize * 1.05;
        return tipsClose && notFist;
    }

    private boolean isOpenPalm(List<NormalizedLandmark> p, float w, float h, double palmSize) {
        return isFingerExtended(p, 8, w, h)
                && isFingerExtended(p, 12, w, h)
                && isFingerExtended(p, 16, w, h)
                && isFingerExtended(p, 20, w, h)
                && dist(p, 4, 8, w, h) > palmSize * 0.55;
    }

    public GestureEvent detect(Bitmap frame) {
        HandLandmarkerResult result = landmarker.detect(new BitmapImageBuilder(frame).build());
        long now = SystemClock.uptimeMillis();

        if (result.landmarks().isEmpty()) {
            palmConfirmFrames = 0;
            fistConfirmFrames = 0;
            pinching = false;
            if (fistActive) {
                fistActive = false;
                palmCooldownUntil = now + 700;
                return new GestureEvent(EventType.FIST_END, 0f, 0f);
            }
            return new GestureEvent(EventType.NONE, 0f, 0f);
        }

        List<NormalizedLandmark> p = result.landmarks().get(0);
        float w = frame.getWidth();
        float h = frame.getHeight();
        double palmSize = Math.max(1.0, dist(p, 0, 9, w, h));

        boolean fistNow = isClosedFist(p, w, h, palmSize);
        boolean pinchNow = !fistNow && isPinch(p, w, h, palmSize);
        boolean palmNow = !fistNow && !pinchNow && isOpenPalm(p, w, h, palmSize);

        if (fistNow) {
            palmConfirmFrames = 0;
            pinching = false;
            float cx = p.get(9).x();
            float cy = p.get(9).y();

            if (!fistActive) {
                fistConfirmFrames++;
                if (fistConfirmFrames >= 2) {
                    fistActive = true;
                    lastFistX = cx;
                    lastFistY = cy;
                    palmCooldownUntil = now + 900;
                    return new GestureEvent(EventType.FIST_START, 0f, 0f);
                }
                return new GestureEvent(EventType.NONE, 0f, 0f);
            } else {
                float dx = cx - lastFistX;
                float dy = cy - lastFistY;
                lastFistX = cx;
                lastFistY = cy;
                palmCooldownUntil = now + 900;
                return new GestureEvent(EventType.FIST_MOVE, dx, dy);
            }
        } else if (fistActive) {
            fistActive = false;
            fistConfirmFrames = 0;
            palmCooldownUntil = now + 800;
            return new GestureEvent(EventType.FIST_END, 0f, 0f);
        } else {
            fistConfirmFrames = 0;
        }

        if (pinchNow) {
            palmConfirmFrames = 0;
            float px = (p.get(4).x() + p.get(8).x()) * 0.5f;
            float py = (p.get(4).y() + p.get(8).y()) * 0.5f;

            if (!pinching) {
                pinching = true;
                pinchStartTime = now;
                pinchStartX = px;
                pinchStartY = py;
                lastPinchX = px;
                lastPinchY = py;
                pinchMoved = false;
                palmCooldownUntil = now + 600;

                if (now - lastQuickPinchReleaseTime <= 550) {
                    lastQuickPinchReleaseTime = 0;
                    pinchMoved = true;
                    return new GestureEvent(EventType.DOUBLE_PINCH, 0f, 0f);
                }
                return new GestureEvent(EventType.NONE, 0f, 0f);
            } else {
                float dx = px - lastPinchX;
                float dy = py - lastPinchY;
                lastPinchX = px;
                lastPinchY = py;

                double totalMove = Math.hypot(px - pinchStartX, py - pinchStartY);
                if (totalMove > 0.03) {
                    pinchMoved = true;
                }
                palmCooldownUntil = now + 600;
                return new GestureEvent(EventType.PINCH_MOVE, dx, dy);
            }
        } else if (pinching) {
            pinching = false;
            long heldDuration = now - pinchStartTime;
            if (!pinchMoved && heldDuration <= 420) {
                lastQuickPinchReleaseTime = now;
            }
            palmCooldownUntil = now + 600;
            return new GestureEvent(EventType.NONE, 0f, 0f);
        }

        if (palmNow && now >= palmCooldownUntil) {
            palmConfirmFrames++;
            if (palmConfirmFrames >= 4) {
                palmConfirmFrames = 0;
                palmCooldownUntil = now + 1800;
                return new GestureEvent(EventType.PALM_TOGGLE, 0f, 0f);
            }
        } else {
            palmConfirmFrames = 0;
        }

        return new GestureEvent(EventType.NONE, 0f, 0f);
    }

    public void close() {
        landmarker.close();
    }
}
