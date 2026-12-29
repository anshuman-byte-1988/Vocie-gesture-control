# Voice Gesture Control v2.0 (Android, Java 17)

Hands-free Android phone control powered by **CameraX + MediaPipe HandLandmarker + AccessibilityService + Material 3 DayNight**.

## Key Features
- **Material 3 DayNight UI + Navigation Drawer**: Home & Permissions, Guidance, Settings (Theme override, Cursor Sensitivity & Responsiveness, Voice Language), About, and Privacy & Terms.
- **Smart Camera Auto-Off**: Turning OFF Hand Gestures immediately calls `cameraProvider.unbindAll()`, removes the camera preview & cursor overlays, and closes the MediaPipe landmarker.
- **Virtual Mouse Hand Gestures**:
  - **Pinch + Move**: Smooth on-screen cursor movement
  - **Double Pinch**: Left Click (tap at cursor)
  - **Punch / Closed Fist**: Right Click (long press)
  - **Punch / Closed Fist + Move**: Hold Right Click & drag/move continuously
  - **Open Palm**: Pause / Resume
- **Global Voice Control & Typing**:
  - Type into any focused text field (`type ...`, `write ...`, `लिखो ...`, `clear text`, `send`)
  - Smart app actions (`search [topic] on YouTube`, `search [topic] on Chrome/Google`)
  - Full English & Hindi navigation commands

## Build APK via GitHub Actions
1. Replace/upload all files from this ZIP into your GitHub repository (keep `.github/workflows/build.yml`).
2. Open the **Actions** tab -> **Build APK** -> download **VoiceGestureControl-apk** from **Artifacts**.
