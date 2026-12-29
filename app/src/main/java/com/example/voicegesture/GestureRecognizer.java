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

import java.util.ArrayDeque;
import java.util.List;

public class GestureRecognizer {

    public enum Gesture { NONE, PALM, PINCH, SWIPE_LEFT, SWIPE_RIGHT }

    private static class TrailPoint {
        final long time;
        final float x;

        TrailPoint(long time, float x) {
            this.time = time;
            this.x = x;
        }
    }

    private final HandLandmarker landmarker;
    // Recent {time, x} positions of the middle of the hand
    private final ArrayDeque<TrailPoint> trail = new ArrayDeque<>();
    private long holdUntil = 0;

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

    private boolean extended(List<NormalizedLandmark> p, int tip, float w, float h) {
        return dist(p, 0, tip, w, h) > dist(p, 0, tip - 2, w, h) * 1.15;
    }

    // Takes a camera frame. The frame is already mirrored, so left and right match what you see.
    public Gesture detect(Bitmap frame) {
        HandLandmarkerResult result = landmarker.detect(new BitmapImageBuilder(frame).build());
        long now = SystemClock.uptimeMillis();

        if (result.landmarks().isEmpty()) {
            trail.clear();
            return Gesture.NONE;
        }

        List<NormalizedLandmark> p = result.landmarks().get(0);
        float w = frame.getWidth();
        float h = frame.getHeight();
        double palmSize = dist(p, 0, 9, w, h);

        trail.addLast(new TrailPoint(now, p.get(9).x()));
        while (!trail.isEmpty() && now - trail.peekFirst().time > 400) {
            trail.removeFirst();
        }

        if (now >= holdUntil && trail.size() > 2) {
            float dx = p.get(9).x() - trail.peekFirst().x;
            if (Math.abs(dx) > 0.25f) {
                trail.clear();
                holdUntil = now + 800;
                return dx > 0 ? Gesture.SWIPE_RIGHT : Gesture.SWIPE_LEFT;
            }
        }

        if (dist(p, 4, 8, w, h) < palmSize * 0.3 && dist(p, 0, 8, w, h) > palmSize) {
            return Gesture.PINCH;
        }

        if (extended(p, 8, w, h) && extended(p, 12, w, h)
                && extended(p, 16, w, h) && extended(p, 20, w, h)) {
            return Gesture.PALM;
        }

        return Gesture.NONE;
    }

    public void close() {
        landmarker.close();
    }
}
