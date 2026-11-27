# Android patch notes

## Fixed
- Theme directory initialization now checks whether `snowify/themes` already exists before calling Capacitor Filesystem `mkdir`. This avoids the repeated `OS-PLUG-FILE-0010` log for an existing directory.
- Playback errors now explain that `LOGIN_REQUIRED` is a YouTube-side account / anti-bot verification response and that Snowify/Firebase sign-in is separate.

## Important playback limitation
This patch does **not** bypass YouTube's `LOGIN_REQUIRED` / "Sign in to confirm you're not a bot" restriction and does not fabricate stream URLs. The current mobile player requests YouTube InnerTube player data without importing a signed-in YouTube session. A Firebase Snowify login does not authenticate those requests with YouTube.

A legitimate playback fix requires a supported YouTube authorization/session flow accepted by Google's policies, or another lawful playback source. Do not treat repeated client spoofing, proxy rotation, or bot-check circumvention as a reliable or supported fix.

## Build
The existing workflow runs `npm run build:mobile` before Capacitor sync, so `src/renderer/mobile-bridge.js` is regenerated from the patched `src/mobile/bridge.js` during the cloud build.
