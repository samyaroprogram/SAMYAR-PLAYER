# SAMYAR PLAYER

**Feel Every Beat.**

Premium, offline-first music player for Android 12+ and Windows 10 x64+.

## Current implementation status
The project has moved beyond the original UI-only starter. It now contains a real local-library/playback implementation in progress:
- Android: MediaStore audio scan, version-aware media permission check, Media3 ExoPlayer + MediaSessionService integration.
- Windows: user-selected folder scan, recursive indexing, Java Sound playback with MP3 SPI support.
- Shared UI: local library, search, queue view, Now Playing, seek, previous/next, and mini-player connected to the platform player.

**This is not yet a complete/release-verified product.** The Windows source compiles and Windows MSI/EXE packages have been produced. Android compilation/device testing is still pending SDK setup. Playback must still be exercised with real audio on both platforms. Persistence, favorites, editable playlists, history/statistics, LRC lyrics, supported audio effects, and optional Wi-Fi sync are not implemented yet. Follow `PRODUCT_SPEC.md`; do not describe planned features as shipped.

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
