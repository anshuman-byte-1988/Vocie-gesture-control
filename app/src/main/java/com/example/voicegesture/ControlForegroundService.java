package com.example.voicegesture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ControlForegroundService extends LifecycleService {

    public static final String ACTION_STOP = "com.example.voicegesture.STOP";
    public static final String CHANNEL_ID = "control";
    public static volatile boolean running = false;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService analysisExecutor = Executors.newSingleThreadExecutor();

    private GestureRecognizer recognizer;
    private SpeechRecognizer speech;
    private VoiceCommandHandler commands;
    private WindowManager windowManager;
    private FrameLayout overlay;
    private ImageView previewImage;
    private TextView statusLabel;

    private boolean paused = false;
    private long lastFrameTime = 0;
    private long lastActionTime = 0;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        super.onStartCommand(intent, flags, startId);
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_STICKY;

        running = true;
        startInForeground();
        commands = new VoiceCommandHandler(this);
        recognizer = new GestureRecognizer(this);
        showOverlay();
        startCamera();
        startListening();
        return START_STICKY;
    }

    private void startInForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, "Voice and gesture control", NotificationManager.IMPORTANCE_LOW));

        Intent stopIntent = new Intent(this, ControlForegroundService.class)
                .setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(
                this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Voice and gesture control is on")
                .setContentText("Camera and microphone are in use")
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(1, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                            | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(1, notification);
        }
    }

    // Small floating camera window, top right, drawn above other apps
    private void showOverlay() {
        if (!Settings.canDrawOverlays(this)) return;

        float density = getResources().getDisplayMetrics().density;
        int w = (int) (110 * density);
        int h = (int) (150 * density);

        previewImage = new ImageView(this);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);

        statusLabel = new TextView(this);
        statusLabel.setTextColor(Color.WHITE);
        statusLabel.setBackgroundColor(0xAA000000);
        statusLabel.setTextSize(11f);
        statusLabel.setPadding(8, 4, 8, 4);
        statusLabel.setText("Starting");

        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.BLACK);
        overlay.addView(previewImage, new FrameLayout.LayoutParams(w, h));
        overlay.addView(statusLabel, new FrameLayout.LayoutParams(
                w, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = (int) (8 * density);
        params.y = (int) (80 * density);

        windowManager = getSystemService(WindowManager.class);
        windowManager.addView(overlay, params);
    }

    private void setStatus(final String text) {
        main.post(() -> {
            if (statusLabel != null) statusLabel.setText(text);
        });
    }

    private void startCamera() {
        final ListenableFuture<ProcessCameraProvider> providerFuture =
                ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            try {
                ProcessCameraProvider provider = providerFuture.get();
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build();
                analysis.setAnalyzer(analysisExecutor, this::analyze);
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
            } catch (Exception e) {
                setStatus("Camera error");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void analyze(ImageProxy image) {
        try {
            long now = System.currentTimeMillis();
            // About 10 frames a second keeps the battery use reasonable
            if (now - lastFrameTime < 100) return;
            lastFrameTime = now;

            Bitmap raw = image.toBitmap();
            Matrix matrix = new Matrix();
            matrix.postRotate(image.getImageInfo().getRotationDegrees());
            matrix.postScale(-1f, 1f);
            final Bitmap frame = Bitmap.createBitmap(
                    raw, 0, 0, raw.getWidth(), raw.getHeight(), matrix, true);
            if (raw != frame) raw.recycle();

            main.post(() -> {
                if (previewImage != null) previewImage.setImageBitmap(frame);
            });

            GestureRecognizer.Gesture gesture = recognizer.detect(frame);
            if (gesture != GestureRecognizer.Gesture.NONE) {
                onGesture(gesture, now);
            }
        } catch (Exception e) {
            setStatus("Camera error");
        } finally {
            image.close();
        }
    }

    private void onGesture(final GestureRecognizer.Gesture g, long now) {
        if (g == GestureRecognizer.Gesture.PALM) {
            if (now - lastActionTime < 1500) return;
            lastActionTime = now;
            paused = !paused;
            setStatus(paused ? "Paused (palm)" : "Resumed (palm)");
            return;
        }
        if (paused || now - lastActionTime < 800) return;
        lastActionTime = now;

        final ControlAccessibilityService svc = ControlAccessibilityService.instance;
        if (svc == null) {
            setStatus("Accessibility is off");
            return;
        }

        main.post(() -> {
            switch (g) {
                case PINCH:
                    svc.tapCenter();
                    setStatus("Pinch: tap");
                    break;
                case SWIPE_LEFT:
                    svc.swipeLeft();
                    setStatus("Swipe left");
                    break;
                case SWIPE_RIGHT:
                    svc.swipeRight();
                    setStatus("Swipe right");
                    break;
                default:
                    break;
            }
        });
    }

    private void startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("No speech recognition");
            return;
        }

        main.post(() -> {
            speech = SpeechRecognizer.createSpeechRecognizer(this);
            speech.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> list =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty() && !list.get(0).trim().isEmpty()) {
                        String text = list.get(0);
                        if (text.toLowerCase(Locale.ROOT).contains("stop listening")) {
                            setStatus("Voice off");
                            return;
                        }
                        if (!paused) setStatus(commands.handle(text));
                    }
                    listenAgain();
                }

                @Override
                public void onError(int error) {
                    listenAgain();
                }

                @Override
                public void onReadyForSpeech(Bundle params) {
                    setStatus("Listening");
                }

                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            listenAgain();
        });
    }

    private void listenAgain() {
        if (!running) return;
        main.postDelayed(() -> {
            if (!running || speech == null) return;
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
            ArrayList<String> languages = new ArrayList<>();
            languages.add("hi-IN");
            languages.add("en-IN");
            intent.putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, languages);
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            try {
                speech.startListening(intent);
            } catch (Exception e) {
                // Try again on the next round
            }
        }, 500);
    }

    @Override
    public void onDestroy() {
        running = false;
        main.removeCallbacksAndMessages(null);
        if (speech != null) speech.destroy();
        if (recognizer != null) recognizer.close();
        analysisExecutor.shutdown();
        if (overlay != null && windowManager != null) {
            windowManager.removeView(overlay);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(@NonNull Intent intent) {
        super.onBind(intent);
        return null;
    }
}
