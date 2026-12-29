package com.example.voicegesture;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.util.Locale;

public class SettingsFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Context ctx = requireContext();

        RadioGroup themeGroup = view.findViewById(R.id.themeRadioGroup);
        int currentTheme = AppPrefs.getThemeMode(ctx);
        if (currentTheme == AppCompatDelegate.MODE_NIGHT_NO) {
            themeGroup.check(R.id.themeLight);
        } else if (currentTheme == AppCompatDelegate.MODE_NIGHT_YES) {
            themeGroup.check(R.id.themeDark);
        } else {
            themeGroup.check(R.id.themeSystem);
        }

        themeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            int mode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            if (checkedId == R.id.themeLight) {
                mode = AppCompatDelegate.MODE_NIGHT_NO;
            } else if (checkedId == R.id.themeDark) {
                mode = AppCompatDelegate.MODE_NIGHT_YES;
            }
            if (mode != AppPrefs.getThemeMode(ctx)) {
                AppPrefs.setThemeMode(ctx, mode);
            }
        });

        MaterialSwitch gesturesSwitch = view.findViewById(R.id.settingsGesturesSwitch);
        MaterialSwitch previewSwitch = view.findViewById(R.id.settingsPreviewSwitch);

        gesturesSwitch.setChecked(AppPrefs.isGesturesEnabled(ctx));
        previewSwitch.setChecked(AppPrefs.isShowPreview(ctx));
        previewSwitch.setEnabled(gesturesSwitch.isChecked());

        gesturesSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            AppPrefs.setGesturesEnabled(ctx, isChecked);
            previewSwitch.setEnabled(isChecked);
            syncService(ctx);
        });

        previewSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            AppPrefs.setShowPreview(ctx, isChecked);
            syncService(ctx);
        });

        TextView sensLabel = view.findViewById(R.id.sensitivityLabel);
        Slider sensSlider = view.findViewById(R.id.sensitivitySlider);
        float sens = AppPrefs.getCursorSensitivity(ctx);
        sensSlider.setValue(Math.max(0.8f, Math.min(3.5f, sens)));
        sensLabel.setText(String.format(Locale.US, "Cursor Sensitivity: %.1fx", sensSlider.getValue()));

        sensSlider.addOnChangeListener((slider, value, fromUser) -> {
            AppPrefs.setCursorSensitivity(ctx, value);
            sensLabel.setText(String.format(Locale.US, "Cursor Sensitivity: %.1fx", value));
        });

        TextView smoothLabel = view.findViewById(R.id.smoothingLabel);
        Slider smoothSlider = view.findViewById(R.id.smoothingSlider);
        float smooth = AppPrefs.getCursorSmoothing(ctx);
        smoothSlider.setValue(Math.max(0.15f, Math.min(0.85f, smooth)));
        smoothLabel.setText(String.format(Locale.US, "Cursor Responsiveness: %d%%",
                Math.round(smoothSlider.getValue() * 100)));

        smoothSlider.addOnChangeListener((slider, value, fromUser) -> {
            AppPrefs.setCursorSmoothing(ctx, value);
            smoothLabel.setText(String.format(Locale.US, "Cursor Responsiveness: %d%%",
                    Math.round(value * 100)));
        });

        MaterialSwitch voiceSwitch = view.findViewById(R.id.settingsVoiceSwitch);
        voiceSwitch.setChecked(AppPrefs.isVoiceEnabled(ctx));
        voiceSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            AppPrefs.setVoiceEnabled(ctx, isChecked);
            syncService(ctx);
        });

        RadioGroup langGroup = view.findViewById(R.id.langRadioGroup);
        String lang = AppPrefs.getVoiceLanguage(ctx);
        if ("en-IN".equals(lang)) {
            langGroup.check(R.id.langEnglishIn);
        } else if ("en-US".equals(lang)) {
            langGroup.check(R.id.langEnglishUs);
        } else {
            langGroup.check(R.id.langHindiEnglish);
        }

        langGroup.setOnCheckedChangeListener((group, checkedId) -> {
            String selected = "hi-IN";
            if (checkedId == R.id.langEnglishIn) {
                selected = "en-IN";
            } else if (checkedId == R.id.langEnglishUs) {
                selected = "en-US";
            }
            AppPrefs.setVoiceLanguage(ctx, selected);
        });
    }

    private void syncService(Context ctx) {
        if (ControlForegroundService.running) {
            ctx.startService(new Intent(ctx, ControlForegroundService.class)
                    .setAction(ControlForegroundService.ACTION_SYNC_SETTINGS));
        }
    }
}
