package com.example.voicegesture;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

public final class AppPrefs {

    private static final String PREFS_NAME = "voice_gesture_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_GESTURES_ENABLED = "gestures_enabled";
    private static final String KEY_VOICE_ENABLED = "voice_enabled";
    private static final String KEY_SHOW_PREVIEW = "show_preview";
    private static final String KEY_CURSOR_SENSITIVITY = "cursor_sensitivity";
    private static final String KEY_CURSOR_SMOOTHING = "cursor_smoothing";
    private static final String KEY_VOICE_LANGUAGE = "voice_language";

    private AppPrefs() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getThemeMode(Context context) {
        return prefs(context).getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public static void setThemeMode(Context context, int mode) {
        prefs(context).edit().putInt(KEY_THEME_MODE, mode).apply();
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    public static void applySavedTheme(Context context) {
        AppCompatDelegate.setDefaultNightMode(getThemeMode(context));
    }

    public static boolean isGesturesEnabled(Context context) {
        return prefs(context).getBoolean(KEY_GESTURES_ENABLED, true);
    }

    public static void setGesturesEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_GESTURES_ENABLED, enabled).apply();
    }

    public static boolean isVoiceEnabled(Context context) {
        return prefs(context).getBoolean(KEY_VOICE_ENABLED, true);
    }

    public static void setVoiceEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_VOICE_ENABLED, enabled).apply();
    }

    public static boolean isShowPreview(Context context) {
        return prefs(context).getBoolean(KEY_SHOW_PREVIEW, true);
    }

    public static void setShowPreview(Context context, boolean show) {
        prefs(context).edit().putBoolean(KEY_SHOW_PREVIEW, show).apply();
    }

    public static float getCursorSensitivity(Context context) {
        return prefs(context).getFloat(KEY_CURSOR_SENSITIVITY, 1.8f);
    }

    public static void setCursorSensitivity(Context context, float sensitivity) {
        prefs(context).edit().putFloat(KEY_CURSOR_SENSITIVITY, sensitivity).apply();
    }

    public static float getCursorSmoothing(Context context) {
        return prefs(context).getFloat(KEY_CURSOR_SMOOTHING, 0.45f);
    }

    public static void setCursorSmoothing(Context context, float smoothing) {
        prefs(context).edit().putFloat(KEY_CURSOR_SMOOTHING, smoothing).apply();
    }

    public static String getVoiceLanguage(Context context) {
        return prefs(context).getString(KEY_VOICE_LANGUAGE, "hi-IN");
    }

    public static void setVoiceLanguage(Context context, String langTag) {
        prefs(context).edit().putString(KEY_VOICE_LANGUAGE, langTag).apply();
    }
}
