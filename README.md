# SAMYAR PLAYER

**Feel Every Beat.**

Premium, offline-first music player for Android 12+ and Windows 10 x64+.

## Current implementation status
The project has moved beyond the original UI-only starter. It now contains a real local-library/playback implementation in progress:
- Android: MediaStore audio scan, version-aware media permission check, Media3 ExoPlayer + MediaSessionService integration.
- Android: automatic library refresh on app launch and MediaStore change notifications; audio downloads indexed by Android are added without a manual re-import.
- Android: explicit normal playback speed (1.0x), compact phone navigation, mobile Now Playing layout, and a More screen for queue, equalizer and settings.
- Windows: user-selected folder scan, recursive indexing, Java Sound playback with MP3 SPI support.
- Shared UI: local library, search, queue view, Now Playing, seek, previous/next, and mini-player connected to the platform player.
- Windows: local favorites, shuffle/repeat, 5-band PCM equalizer and playback-data visualizer.
- Shared foundations: LRC timestamp parsing and a tested playback-sync message validator/replay-sequence guard.

**This is not yet a complete/release-verified product.** Windows compilation and MSI/EXE packaging are verified. A fresh Android CI APK build has passed, but real-device UI/audio checks are still required. Android's MediaStore is used as the persistent source of truth for local audio; the app rebuilds its in-app list on launch and watches for new indexed audio while open. This is not a private copied/imported library, so files removed from the device disappear from the list. Local favorites now persist on Android and Windows, and Android shuffle/repeat controls are connected to Media3. Editable/persistent playlists and queue, listening history/statistics, the LRC lyrics screen, Android audio effects, and actual SAMYAR Connect networking/pairing are not implemented yet. The sync validator is not network authentication or encryption. Follow `PRODUCT_SPEC.md`; do not describe planned features as shipped.

## Product rules
- Core player works offline.
- No mandatory account, paid API, VPS, hosted backend, cloud database, or subscription.
- Android playback uses AndroidX Media3 in `androidMain`, hosted by a MediaSessionService.
- Windows uses a separate, documented desktop audio engine in `desktopMain`.
- Local Wi-Fi sync is optional and must never use a cloud relay.
- No third-party music downloads or cloud/microphone music recognition.

## Requirements
- JDK 17+ (the current environment uses JDK 21)
- Android SDK Platform 36 for current starter configuration
- Windows x64 for desktop packaging
- Use the included Gradle wrapper (`gradlew` / `gradlew.bat`)

## Build commands
Android debug APK:
`./gradlew :composeApp:assembleDebug` (Windows: `gradlew.bat :composeApp:assembleDebug`)

Windows app:
`gradlew.bat :composeApp:run`

Windows installers:
`gradlew.bat :composeApp:packageMsi :composeApp:packageExe`

## Documents
- `PRODUCT_SPEC.md`: complete agreed product requirements and acceptance criteria.
- `docs/ANDROID_SDK_SETUP.md`: official Windows SDK downloads and manual installation steps for building the Android APK.
- `CLAUDE_PROMPT.md`: execution prompt for implementing the product, not merely polishing the UI.
- `docs/ROADMAP.md`: staged implementation checklist.
- `docs/BUILD.md`: build notes.
- `GITHUB_BUILD.md`: CI build notes.
- `BUILD_REPORT.md`: exact local build and artifact verification results.
