# Snowify for Android

This source tree contains the Android/Capacitor port of Snowify.

## Target

- Minimum Android version: Android 12 (API 31)
- UI language: English (the renderer document is `lang="en"`)
- Application ID: `cc.snowify.app`
- Native playback: AndroidX Media3 / ExoPlayer with a media-session foreground service
- App shell: Capacitor Android WebView; the existing Snowify renderer is reused with mobile-specific bridge code

## Build a debug APK

Requirements:

- Node.js 20 or newer
- JDK 21
- Android SDK with Android SDK Platform 36 and Build Tools installed
- Android SDK environment configured (`ANDROID_HOME` or `ANDROID_SDK_ROOT`)
- Internet access for the first dependency/Gradle download

From the repository root:

```bash
npm ci
npm run apk
```

The build script bundles `src/mobile/bridge.js`, syncs the Capacitor Android project, and builds the debug APK.

Output:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

To install on a connected Android device with USB debugging enabled:

```bash
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

Alternatively, open the `android/` directory in Android Studio, let Gradle sync, then run the `app` configuration on an Android 12+ device or emulator.

## Included mobile adaptations

- Capacitor bridge that substitutes Electron-only APIs with mobile-compatible implementations/no-ops
- YouTube Music metadata/search and stream URL retrieval through the mobile InnerTube client
- Native Media3 playback and Android media notification / lock-screen controls
- Mobile synced-lyrics lookup through LRCLIB
- Mobile-specific responsive CSS already included in the renderer
- Firebase authentication and cloud sync use the Firebase project configuration embedded in the mobile bridge

## Important notes

- This archive is source code, not a prebuilt or signed APK.
- A release APK/AAB needs a signing key and a release build configuration.
- YouTube Music endpoints and client identifiers can change; playback/search may need maintenance if Google changes them.
- Cloud Sync depends on the Firebase project's current configuration and security rules. The absence of `google-services.json` does not prevent this app's current JS Firebase Auth/Firestore setup from compiling.
- Test on a real Android 12+ device before distributing. A successful build alone does not guarantee every streaming endpoint works on every account/network.
