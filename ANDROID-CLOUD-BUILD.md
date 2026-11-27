# Build Snowify Android APK in the cloud (no local installs)

This repository includes a GitHub Actions workflow at `.github/workflows/android-apk.yml`.
It builds a debug APK on GitHub-hosted Ubuntu using Node.js, Java 21, Android SDK 36,
Capacitor and Gradle. You do not need to install these tools on your own computer.

## Run the build

1. Create a repository on GitHub and upload the **contents** of this project (keep the
   `.github/workflows/android-apk.yml` path intact; do not upload only the ZIP archive).
2. Open the repository's **Actions** tab.
3. Select **Build Snowify Android APK** in the workflow list.
4. Press **Run workflow**, then press the green **Run workflow** button in the menu.
5. Wait for the run to finish with a green check mark.
6. Open that run, scroll to **Artifacts**, and download `Snowify-Android-debug-APK`.
7. Extract the downloaded artifact ZIP. The APK inside is `app-debug.apk`.

The workflow creates a debug APK, not a Play Store release. Android may ask you to
allow installation from the browser or file manager. Only install APKs you trust.

## Compatibility

The project's current Android `minSdkVersion` is 24, so Android 12 and newer are
within the declared supported range. This workflow does not change the app's
runtime behavior or guarantee that all features work on every device; test the APK.

## Troubleshooting

If the run fails, open the failed job and copy the first actual error from the log.
The artifact is published only when the APK build succeeds.
