# Android playback troubleshooting

The mobile player previously always selected the `ANDROID_VR` InnerTube client, despite defining `ANDROID` and `IOS` profiles. `src/mobile/ytm-client.js` now tries the configured profiles in sequence and uses the first response that is playable.

This is a compatibility fallback, not an authentication bypass. YouTube may still return `LOGIN_REQUIRED` for every profile when it requires account or anti-bot verification. In that case, playback cannot be guaranteed without a supported YouTube sign-in/session flow or a different lawful audio source.

The Android workflow runs `npm run build:mobile`, which regenerates `src/renderer/mobile-bridge.js` from the mobile source before building the APK.
