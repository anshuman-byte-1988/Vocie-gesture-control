package com.example.voicegesture;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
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
import android.util.DisplayMetrics;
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

    public static final String ACTION_START = "com.example.voicegesture.START";
    public static final String ACTION_STOP = "com.example.voicegesture.STOP";
    public static final String ACTION_SYNC_SETTINGS = "com.example.voicegesture.SYNC_SETTINGS";
    public static final String CHANNEL_ID = "control";
    public static volatile boolean running = false;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService analysisExecutor = Executors.newSingleThreadExecutor();
    private final Object recognizerLock = new Object();

    private ProcessCameraProvider cameraProvider;
    private GestureRecognizer recognizer;
    private SpeechRecognizer speech;
    private VoiceCommandHandler commands;

    private WindowManager windowManager;
    private FrameLayout cameraOverlay;
    private ImageView previewImage;
    private TextView statusLabel;

    private CursorOverlayView cursorView;
    private WindowManager.LayoutParams cursorParams;
    private float cursorX = 300f;
    private float cursorY = 600f;
    private float smoothDx = 0f;
    private float smoothDy = 0f;

    private boolean cameraBound = false;
    private boolean voiceActive = false;
    private boolean paused = false;
    private long lastFrameTime = 0;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        super.onStartCommand(intent, flags, startId);
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_SYNC_SETTINGS.equals(action)) {
            if (running) {
                applyFeatureState();
            }
            return START_STICKY;
        }

        if (!running) {
            running = true;
            DisplayMetrics dm = getResources().getDisplayMetrics();
            cursorX = dm.widthPixels / 2f;
            cursorY = dm.heightPixels / 2f;
            commands = new VoiceCommandHandler(this);
            windowManager = getSystemService(WindowManager.class);
        }

        applyFeatureState();
        return START_STICKY;
    }

    private void applyFeatureState() {
        boolean wantGestures = AppPrefs.isGesturesEnabled(this) && hasPermission(Manifest.permission.CAMERA);
        boolean wantVoice = AppPrefs.isVoiceEnabled(this) && hasPermission(Manifest.permission.RECORD_AUDIO);

        if (!wantGestures && !wantVoice) {
            running = false;
            stopSelf();
            return;
        }

        updateForegroundNotification(wantGestures, wantVoice);

        if (wantGestures) {
            startGesturesAndCamera();
        } else {
            stopGesturesAndCamera();
        }

        if (wantVoice) {
            if (!voiceActive) startListening();
        } else {
            stopListening();
        }
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void updateForegroundNotification(boolean camOn, boolean voiceOn) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, "Voice and gesture control", NotificationManager.IMPORTANCE_LOW));

        Intent stopIntent = new Intent(this, ControlForegroundService.class).setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(
                this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        String subtitle;
        if (camOn && voiceOn) {
            subtitle = "Hand mouse (camera) & global voice active";
        } else if (camOn) {
            subtitle = "Hand mouse (camera) active • Voice off";
        } else {
            subtitle = "Global voice active • Camera off";
        }

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Voice Gesture Control")
                .setContentText(subtitle)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            int fgsTypes = 0;
            if (camOn) fgsTypes |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
            if (voiceOn) fgsTypes |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            startForeground(1, notification, fgsTypes);
        } else {
            startForeground(1, notification);
        }
    }

    private void startGesturesAndCamera() {
        showCursorOverlay();
        if (AppPrefs.isShowPreview(this)) {
            showCameraPreviewOverlay();
        } else {
            removeCameraPreviewOverlay();
        }

        synchronized (recognizerLock) {
            if (recognizer == null) {
                try {
                    recognizer = new GestureRecognizer(this);
                } catch (Exception e) {
                    setStatus("Model error");
                    return;
                }
            }
        }

        if (cameraBound) return;
        cameraBound = true;

        final ListenableFuture<ProcessCameraProvider> providerFuture =
                ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            if (!running || !AppPrefs.isGesturesEnabled(this)) {
                cameraBound = false;
                return;
            }
            try {
                cameraProvider = providerFuture.get();
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build();
                analysis.setAnalyzer(analysisExecutor, this::analyze);
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
                setStatus("Gestures ready");
            } catch (Exception e) {
                cameraBound = false;
                setStatus("Camera error");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void stopGesturesAndCamera() {
        cameraBound = false;
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (Exception ignored) {
            }
        }
        ControlAccessibilityService svc = ControlAccessibilityService.instance;
        if (svc != null) svc.endHoldDrag();

        removeCameraPreviewOverlay();
        removeCursorOverlay();

        analysisExecutor.execute(() -> {
            synchronized (recognizerLock) {
                if (recognizer != null) {
                    recognizer.close();
                    recognizer = null;
                }
            }
        });
    }

    private void showCameraPreviewOverlay() {
        if (!Settings.canDrawOverlays(this) || cameraOverlay != null || windowManager == null) return;

        float density = getResources().getDisplayMetrics().density;
        int w = (int) (110 * density);
        int h = (int) (148 * density);

        previewImage = new ImageView(this);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);

        statusLabel = new TextView(this);
        statusLabel.setTextColor(Color.WHITE);
        statusLabel.setBackgroundColor(0xBB000000);
        statusLabel.setTextSize(10.5f);
        statusLabel.setPadding(8, 4, 8, 4);
        statusLabel.setText("Active");

        cameraOverlay = new FrameLayout(this);
        cameraOverlay.setBackgroundColor(Color.BLACK);
        cameraOverlay.addView(previewImage, new FrameLayout.LayoutParams(w, h));
        cameraOverlay.addView(statusLabel, new FrameLayout.LayoutParams(
                w, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = (int) (8 * density);
        params.y = (int) (72 * density);

        windowManager.addView(cameraOverlay, params);
    }

    private void removeCameraPreviewOverlay() {
        if (cameraOverlay != null && windowManager != null) {
            try {
                windowManager.removeView(cameraOverlay);
            } catch (Exception ignored) {
            }
        }
        cameraOverlay = null;
        previewImage = null;
        statusLabel = null;
    }

    private void showCursorOverlay() {
        if (!Settings.canDrawOverlays(this) || cursorView != null || windowManager == null) return;

        float density = getResources().getDisplayMetrics().density;
        int size = (int) (34 * density);

        cursorView = new CursorOverlayView(this);
        cursorParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        cursorParams.gravity = Gravity.TOP | Gravity.START;
        cursorParams.x = (int) cursorX;
        cursorParams.y = (int) cursorY;

        windowManager.addView(cursorView, cursorParams);
    }

    private void removeCursorOverlay() {
        if (cursorView != null && windowManager != null) {
            try {
                windowManager.removeView(cursorView);
            } catch (Exception ignored) {
            }
        }
        cursorView = null;
        cursorParams = null;
    }

    private void moveCursorBy(float normDx, float normDy, CursorOverlayView.Mode mode) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float sensitivity = AppPrefs.getCursorSensitivity(this);
        float alpha = AppPrefs.getCursorSmoothing(this);

        float rawDx = normDx * dm.widthPixels * sensitivity;
        float rawDy = normDy * dm.heightPixels * sensitivity;

        smoothDx = alpha * rawDx + (1f - alpha) * smoothDx;
        smoothDy = alpha * rawDy + (1f - alpha) * smoothDy;

        cursorX = Math.max(8f, Math.min(dm.widthPixels - 8f, cursorX + smoothDx));
        cursorY = Math.max(8f, Math.min(dm.heightPixels - 8f, cursorY + smoothDy));

        final int px = (int) cursorX;
        final int py = (int) cursorY;
        main.post(() -> {
            if (cursorView != null && cursorParams != null && windowManager != null) {
                cursorView.setMode(mode);
                cursorParams.x = px;
                cursorParams.y = py;
                try {
                    windowManager.updateViewLayout(cursorView, cursorParams);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void setCursorMode(CursorOverlayView.Mode mode) {
        main.post(() -> {
            if (cursorView != null) cursorView.setMode(mode);
        });
    }

    private void setStatus(final String text) {
        main.post(() -> {
            if (statusLabel != null) statusLabel.setText(text);
        });
    }

    private void analyze(ImageProxy image) {
        try {
            if (!cameraBound || !AppPrefs.isGesturesEnabled(this)) return;

            long now = System.currentTimeMillis();
            if (now - lastFrameTime < 65) return;
            lastFrameTime = now;

            Bitmap raw = image.toBitmap();
            Matrix matrix = new Matrix();
            matrix.postRotate(image.getImageInfo().getRotationDegrees());
            matrix.postScale(-1f, 1f);
            final Bitmap frame = Bitmap.createBitmap(
                    raw, 0, 0, raw.getWidth(), raw.getHeight(), matrix, true);
            if (raw != frame) raw.recycle();

            if (previewImage != null) {
                main.post(() -> {
                    if (previewImage != null) previewImage.setImageBitmap(frame);
                });
            }

            GestureRecognizer.GestureEvent event;
            synchronized (recognizerLock) {
                if (recognizer == null) return;
                event = recognizer.detect(frame);
            }
            handleGestureEvent(event);
        } catch (Exception e) {
            setStatus("Camera error");
        } finally {
            image.close();
        }
    }

    private void handleGestureEvent(GestureRecognizer.GestureEvent event) {
        if (event.type == GestureRecognizer.EventType.PALM_TOGGLE) {
            paused = !paused;
            setStatus(paused ? "Paused (palm)" : "Resumed");
            setCursorMode(CursorOverlayView.Mode.IDLE);
            return;
        }
        if (paused) return;

        final ControlAccessibilityService svc = ControlAccessibilityService.instance;

        switch (event.type) {
            case PINCH_MOVE:
                moveCursorBy(event.dx, event.dy, CursorOverlayView.Mode.MOVING);
                setStatus("Moving cursor");
                break;

            case DOUBLE_PINCH:
                if (svc == null) {
                    setStatus("Accessibility off");
                    return;
                }
                setCursorMode(CursorOverlayView.Mode.LEFT_CLICK);
                main.post(() -> svc.tapAt(cursorX, cursorY));
                main.postDelayed(() -> setCursorMode(CursorOverlayView.Mode.IDLE), 250);
                setStatus("Left click");
                break;

            case FIST_START:
                if (svc == null) {
                    setStatus("Accessibility off");
                    return;
                }
                smoothDx = 0f;
                smoothDy = 0f;
                setCursorMode(CursorOverlayView.Mode.RIGHT_DRAG);
                svc.beginHoldDrag(cursorX, cursorY);
                setStatus("Right-click / Drag");
                break;

            case FIST_MOVE:
                if (svc == null) return;
                moveCursorBy(event.dx, event.dy, CursorOverlayView.Mode.RIGHT_DRAG);
                svc.updateHoldDrag(cursorX, cursorY);
                break;

            case FIST_END:
                if (svc != null) svc.endHoldDrag();
                setCursorMode(CursorOverlayView.Mode.IDLE);
                setStatus("Released");
                break;

            default:
                setCursorMode(CursorOverlayView.Mode.IDLE);
                break;
        }
    }

    private void startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("No speech engine");
            return;
        }
        voiceActive = true;
        main.post(() -> {
            if (!running || !voiceActive) return;
            if (speech != null) speech.destroy();
            speech = SpeechRecognizer.createSpeechRecognizer(this);
            speech.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> list =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty() && !list.get(0).trim().isEmpty()) {
                        String text = list.get(0);
                        if (text.toLowerCase(Locale.ROOT).contains("stop listening")) {
                            setStatus("Voice paused");
                            stopListening();
                            return;
                        }
                        if (!paused) {
                            setStatus(commands.handle(text, cursorX, cursorY));
                        }
                    }
                    listenAgain(350);
                }

                @Override
                public void onError(int error) {
                    long delay = (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) ? 1200 : 600;
                    listenAgain(delay);
                }

                @Override
                public void onReadyForSpeech(Bundle params) {
                    setStatus("Listening...");
                }

                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            listenAgain(200);
        });
    }

    private void stopListening() {
        voiceActive = false;
        main.post(() -> {
            if (speech != null) {
                try {
                    speech.stopListening();
                    speech.destroy();
                } catch (Exception ignored) {
                }
                speech = null;
            }
        });
    }

    private void listenAgain(long delayMs) {
        if (!running || !voiceActive) return;
        main.postDelayed(() -> {
            if (!running || !voiceActive || speech == null) return;
            String primaryLang = AppPrefs.getVoiceLanguage(this);
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLang);
            ArrayList<String> languages = new ArrayList<>();
            languages.add(primaryLang);
            if (!"en-IN".equals(primaryLang)) languages.add("en-IN");
            if (!"hi-IN".equals(primaryLang)) languages.add("hi-IN");
            intent.putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, languages);
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            try {
                speech.startListening(intent);
            } catch (Exception e) {
                listenAgain(1000);
            }
        }, delayMs);
    }

    @Override
    public void onDestroy() {
        running = false;
        main.removeCallbacksAndMessages(null);
        stopListening();
        stopGesturesAndCamera();
        analysisExecutor.shutdown();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(@NonNull Intent intent) {
        super.onBind(intent);
        return null;
    }
}
