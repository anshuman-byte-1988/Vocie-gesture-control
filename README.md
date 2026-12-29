# Voice Gesture Control (Android, Java)

Control your Android phone using **hand gestures** (MediaPipe Hand Landmarker) and **Hindi/English voice commands** via an Accessibility Service and floating camera overlay.

## Build the APK on GitHub (No PC needed)

1. Unzip this archive.
2. Create a new GitHub repository and upload all extracted files/folders (including the hidden `.github/workflows/build.yml` file) to the root of the repository.
3. Open the **Actions** tab in GitHub, select **Build APK**, and click **Run workflow** (or wait for the automatic build triggered on push).
4. Once finished (~5 minutes), open the completed workflow run and download **VoiceGestureControl-apk** from **Artifacts**.
5. Unzip the downloaded artifact and install `app-debug.apk` on your Android phone (Android 8.0 / API 26+).

## First-Time Setup on Phone

1. Tap **1. Allow camera, microphone and overlay** and grant all requested permissions.
2. Tap **2. Turn on accessibility control** and enable **Voice Gesture Control** in Accessibility settings.
3. Tap **3. Start**.
