# Android playback troubleshooting

The mobile player previously always selected the `ANDROID_VR` InnerTube client, despite defining `ANDROID` and `IOS` profiles. `src/mobile/ytm-client.js` now tries the configured profiles in sequence and uses the first response that is playable.

This is a compatibility fallback, not an authentication bypass. YouTube may still return `LOGIN_REQUIRED` for every profile when it requires account or anti-bot verification. In that case, playback cannot be guaranteed without a supported YouTube sign-in/session flow or a different lawful audio source.

The Android workflow runs `npm run build:mobile`, which regenerates `src/renderer/mobile-bridge.js` from the mobile source before building the APK.

## Anti-bot (LOGIN_REQUIRED) mitigations
- `ensureVisitorData()` fetches a real anonymous visitorData before `/player` requests.
- Origin/Referer headers are no longer sent with native client profiles.
- Client order: ANDROID_VR 1.71.26, ANDROID_MUSIC, IOS, ANDROID; on LOGIN_REQUIRED the session is reset and the chain retried once.
- Piped/Invidious instances are queried in parallel as a last resort for any non-OK status.
- `bridge.js` uses `ensureDir()` (stat before mkdir) to avoid OS-PLUG-FILE-0010 log errors.

## Native yt-dlp on Android (main fix for LOGIN_REQUIRED)
Desktop Snowify resolves streams with the yt-dlp binary. Android now does the same:
- `android/app/build.gradle` adds `io.github.junkfood02.youtubedl-android:library` (embedded Python + yt-dlp; ABIs limited to arm64-v8a/armeabi-v7a).
- `YtDlpPlugin.java` (Capacitor plugin `YtDlp`) runs `yt-dlp --dump-json -f <format>`, trying: default clients, android_vr, mweb, tv. yt-dlp is self-updated from GitHub every 12 h and once more after a total failure.
- `ytm-client.js` calls the plugin first; the old InnerTube + Piped/Invidious path stays as a fallback.
- ExoPlayer uses the User-Agent yt-dlp reported for the resolved URL (`MainActivity.streamUserAgent`).
- First launch needs internet: python is unpacked (a few seconds) and yt-dlp is updated before the first track plays.

## YouTube sign-in (cookies) for the bot check
yt-dlp on the phone answers "Sign in to confirm you're not a bot" when YouTube flags the IP/session.
- On that error the app offers a one-time YouTube login (`YtLoginActivity`, a WebView). On "Готово" the session cookies are exported in Netscape format to `files/ytdlp-cookies.txt`.
- `YtDlpPlugin` then passes `--cookies` and tries authenticated attempts first; anonymous clients stay as a fallback.
- JS API: `window.snowify.youtubeLogin()` / `window.snowify.youtubeLogout()`.
- Use a secondary Google account.
- Errors from the plugin now include the yt-dlp version and each client's error, for diagnostics.
