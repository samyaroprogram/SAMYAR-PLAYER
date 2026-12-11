# SAMYAR PLAYER

**Feel Every Beat.**

Premium, offline-first music player for Android 12+ and Windows 10 x64+.

## Current implementation status
The project has moved beyond the original UI-only starter. It now contains a real local-library/playback implementation in progress:
- Android: MediaStore audio scan, version-aware media permission check, Media3 ExoPlayer + MediaSessionService integration.
- Android: automatic library refresh on app launch and MediaStore change notifications; audio downloads indexed by Android are added without a manual re-import.
- Android: explicit normal playback speed (1.0x), compact phone navigation, mobile Now Playing layout, and a More screen for queue, equalizer and settings.
- Windows: user-selected folder scan, recursive indexing, Java Sound playback with MP3 SPI support.
- Shared UI: local library, search, editable/reorderable persistent queue, editable playlists, Now Playing, seek, previous/next, listening statistics and a mini-player connected to the platform player.
- Local persistence: favorites, playlists, queue order and listening history use Android SharedPreferences and chunked Windows Preferences. This is local durable storage, not yet the SQLDelight/SQLite repository and migration layer in the full specification.
- Windows: shuffle/repeat preferences, 5-band PCM equalizer with saved gains/presets and playback-data visualizer. Android: Media3 shuffle/repeat preferences and a native audio-session Equalizer bridge with saved gains/presets when the device exposes the effect.
- Lyrics: timestamped LRC screen with active-line highlighting and same-folder `.lrc` sidecar lookup.
- SAMYAR Connect: manual private-IPv4 host/client pairing and remote playback commands. It uses ephemeral P-256 ECDH, a six-digit code confirmed on both devices, directional AES-GCM encryption + HMAC-SHA256 authentication, monotonic command sequences, frame limits and same-subnet checks.

**This is an implementation build, not a release-certified product.** Shared/Desktop compilation and tests have passed in the current working copy. Android-specific compilation still requires a GitHub Actions build because this Windows workspace has no configured Android SDK; real-phone UI/audio tests are also pending. Android's MediaStore remains the source of truth for audio, so newly downloaded files appear after Android indexes them and removed files disappear from the list. Playlists, queue, favorites and history are persisted locally, but the full SQLite schema/migrations and backup/restore layer are not implemented. SAMYAR Connect currently provides manual-IP remote playback control only: no mDNS/QR discovery, audio transfer, shared library/queue synchronization, persistent trusted-device list or revocation UI. Two-device Android/Windows security and firewall tests are still required before treating it as release-ready. The Connect transport encrypts and authenticates commands, but no claim is made that the end-to-end feature has passed external security review. Follow `PRODUCT_SPEC.md` and the remaining items in `docs/ROADMAP.md`.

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
