package com.example.voicegesture;

import android.app.Application;

public class VoiceGestureApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppPrefs.applySavedTheme(this);
    }
}
