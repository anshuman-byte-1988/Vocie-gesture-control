package com.example.voicegesture;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private TextView statusText;
    private TextView permRuntimeStatus;
    private TextView permOverlayStatus;
    private TextView permAccessStatus;
    private MaterialSwitch gesturesSwitch;
    private MaterialSwitch voiceSwitch;
    private boolean updatingUi = false;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> refreshUI());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        statusText = view.findViewById(R.id.statusText);
        permRuntimeStatus = view.findViewById(R.id.permRuntimeStatus);
        permOverlayStatus = view.findViewById(R.id.permOverlayStatus);
        permAccessStatus = view.findViewById(R.id.permAccessStatus);
        gesturesSwitch = view.findViewById(R.id.homeGesturesSwitch);
        voiceSwitch = view.findViewById(R.id.homeVoiceSwitch);

        view.findViewById(R.id.permissionsBtn).setOnClickListener(v -> requestRuntimePermissions());
        view.findViewById(R.id.overlayBtn).setOnClickListener(v -> openOverlaySettings());
        view.findViewById(R.id.accessibilityBtn).setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        view.findViewById(R.id.startBtn).setOnClickListener(v -> startControlService());
        view.findViewById(R.id.stopBtn).setOnClickListener(v -> stopControlService());

        gesturesSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) return;
            Context ctx = requireContext();
            AppPrefs.setGesturesEnabled(ctx, isChecked);
            syncRunningService();
            refreshUI();
        });

        voiceSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) return;
            Context ctx = requireContext();
            AppPrefs.setVoiceEnabled(ctx, isChecked);
            syncRunningService();
            refreshUI();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshUI();
    }

    private void requestRuntimePermissions() {
        List<String> needed = new ArrayList<>();
        needed.add(Manifest.permission.CAMERA);
        needed.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        permissionLauncher.launch(needed.toArray(new String[0]));
    }

    private void openOverlaySettings() {
        Context ctx = requireContext();
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + ctx.getPackageName())));
    }

    private void startControlService() {
        Context ctx = requireContext();
        boolean gesturesOn = AppPrefs.isGesturesEnabled(ctx);
        boolean voiceOn = AppPrefs.isVoiceEnabled(ctx);

        if (!gesturesOn && !voiceOn) {
            Toast.makeText(ctx, "Enable Hand Gestures or Voice Control first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (gesturesOn && !hasPerm(Manifest.permission.CAMERA)) {
            Toast.makeText(ctx, "Allow Camera permission for Hand Gestures", Toast.LENGTH_SHORT).show();
            return;
        }
        if (voiceOn && !hasPerm(Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(ctx, "Allow Microphone permission for Voice Control", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(ctx, ControlForegroundService.class)
                .setAction(ControlForegroundService.ACTION_START);
        ContextCompat.startForegroundService(ctx, intent);
        statusText.postDelayed(this::refreshUI, 250);
    }

    private void stopControlService() {
        Context ctx = requireContext();
        ctx.startService(new Intent(ctx, ControlForegroundService.class)
                .setAction(ControlForegroundService.ACTION_STOP));
        statusText.postDelayed(this::refreshUI, 200);
    }

    private void syncRunningService() {
        Context ctx = requireContext();
        if (ControlForegroundService.running) {
            ctx.startService(new Intent(ctx, ControlForegroundService.class)
                    .setAction(ControlForegroundService.ACTION_SYNC_SETTINGS));
        }
    }

    private boolean hasPerm(String permission) {
        return ContextCompat.checkSelfPermission(requireContext(), permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshUI() {
        if (!isAdded()) return;
        Context ctx = requireContext();

        boolean cam = hasPerm(Manifest.permission.CAMERA);
        boolean mic = hasPerm(Manifest.permission.RECORD_AUDIO);
        boolean overlay = Settings.canDrawOverlays(ctx);
        boolean access = ControlAccessibilityService.instance != null;
        boolean running = ControlForegroundService.running;

        updatingUi = true;
        gesturesSwitch.setChecked(AppPrefs.isGesturesEnabled(ctx));
        voiceSwitch.setChecked(AppPrefs.isVoiceEnabled(ctx));
        updatingUi = false;

        statusText.setText(running ? "Service: Running" : "Service: Stopped");
        statusText.setTextColor(ContextCompat.getColor(ctx,
                running ? R.color.status_ok : R.color.text_primary));

        permRuntimeStatus.setText("Camera: " + (cam ? "Allowed" : "Missing")
                + "  •  Microphone: " + (mic ? "Allowed" : "Missing"));
        permRuntimeStatus.setTextColor(ContextCompat.getColor(ctx,
                (cam && mic) ? R.color.status_ok : R.color.status_warn));

        permOverlayStatus.setText("Virtual Cursor Overlay: " + (overlay ? "Allowed" : "Not allowed"));
        permOverlayStatus.setTextColor(ContextCompat.getColor(ctx,
                overlay ? R.color.status_ok : R.color.status_warn));

        permAccessStatus.setText("Accessibility Control: " + (access ? "Enabled" : "Disabled"));
        permAccessStatus.setTextColor(ContextCompat.getColor(ctx,
                access ? R.color.status_ok : R.color.status_warn));
    }
}
