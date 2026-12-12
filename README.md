# SAMYAR PLAYER

**Feel Every Beat.**  
An offline-first local music player for Android and Windows.

SAMYAR PLAYER plays music stored on your own devices. No mandatory account, subscription, hosted backend, or cloud music library.

## Platforms
- Android 12+ (API 31+)
- Windows 10/11 x64

## Features
- Local music library and search
- Android MediaStore indexing and refresh
- Windows user-selected folder scanning
- Playback controls, seek bar, mini-player and Now Playing
- Editable queue, playlists and favorites
- Shuffle and repeat
- Listening history and local statistics
- Timestamped LRC lyrics
- Five-band Windows PCM equalizer
- Android native Equalizer bridge when supported by the device
- SAMYAR Connect for encrypted two-device playback sync and explicit audio-file sharing over a private LAN

## فارسی
راهنمای کامل نصب، استفاده، قابلیت‌ها، SAMYAR Connect، حریم خصوصی و محدودیت‌های فعلی:

**[مطالعه راهنمای فارسی](docs/راهنمای-فارسی.md)**

## Downloads
Current CI builds are available from the workflow page:
- [Android APK artifact](https://github.com/samyaroprogram/SAMYAR-PLAYER/actions/workflows/build.yml)
- [Windows MSI / EXE artifacts](https://github.com/samyaroprogram/SAMYAR-PLAYER/actions/workflows/build.yml)

Open the latest successful run and download the artifact named `SAMYAR-PLAYER-Android-APK` or `SAMYAR-PLAYER-Windows`. Stable 0.2.0 release downloads are available [here](https://github.com/samyaroprogram/SAMYAR-PLAYER/releases/tag/v0.2.0).

> CI artifacts have limited retention and are not stable releases. Do not treat them as release-certified until real-device playback, Android UI, equalizer, and two-device LAN tests are complete.

## Build
Requirements: JDK 17+, Android SDK Platform 36 for Android builds, and Windows x64 for desktop packaging.

```bash
# Android debug APK
./gradlew :composeApp:assembleDebug

# Windows app
./gradlew :composeApp:run

# Windows installers (run on Windows)
./gradlew.bat :composeApp:packageMsi :composeApp:packageExe
```

## Documentation
- [Persian user guide](docs/راهنمای-فارسی.md)
- [Product and engineering specification](PRODUCT_SPEC.md)
- [Roadmap](docs/ROADMAP.md)
- [Build report](BUILD_REPORT.md)

## Current status
SAMYAR PLAYER 0.2.0 Android APK and Windows MSI/EXE builds all passed GitHub Actions; all eight desktop tests passed. Some features still require physical-device validation; see the Persian guide and build report for limitations. SAMYAR Connect can transfer one user-selected audio track (up to 50 MB) over its encrypted paired LAN session and keep playback positions synchronized; library/queue synchronization and real two-device acceptance testing remain outstanding.

## License
See the repository license file.
