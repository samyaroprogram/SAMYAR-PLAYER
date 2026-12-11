# SAMYAR PLAYER — Local Build Report

**Report date:** 2026-12-11  
**Workspace:** `C:\Users\Asus\Downloads\_audit_SAMYAR_PLAYER\SAMYAR-PLAYER`  
**JDK:** Microsoft OpenJDK 21.0.13  
**Gradle:** 8.13 (project wrapper)

## Implemented in this working copy

- Shared `MusicTrack` model and `MusicPlatform` abstraction.
- Windows folder picker and recursive local audio scan for MP3, WAV, AIFF/AIF, and AU.
- Windows Java Sound playback implementation with MP3 SPI decoder dependency.
- Android MediaStore scanner and version-aware `READ_MEDIA_AUDIO` / legacy permission handling.
- Android Media3 ExoPlayer + MediaSessionService source integration.
- Rebuilt shared UI with a premium dark desktop layout, sidebar navigation, dashboard, track library, search, queue view, expanded Now Playing screen, and mini-player.
- Added a desktop 5-band PCM DSP equalizer (±12 dB) and a live signal visualizer derived from decoded playback samples; no microphone capture.
- Removed the blocking playback-thread join from UI-triggered track changes and added generation-based playback cancellation to prevent stale workers from mutating the active playback state.
- Changed seeking to preview the scrub position while dragging and perform one seek on release; removed redundant stop/restart during seek.
- Replaced compressed-stream `skip()` seeking with decoded-PCM frame discard, so seek targets are based on decoded audio time rather than codec-specific skip behavior.
- Playback position now follows the audio output line's rendered microsecond position; seeking preserves the paused/playing state.
- Added desktop Shuffle and Repeat Off/All/One controls, including end-of-track behavior that does not unexpectedly wrap when Repeat is Off.
- Added a Favorites page, a Now Playing heart toggle, and local Windows Preferences persistence for saved track IDs.
- Fake/demo tracks are no longer used by the active application entry points.

## Verified commands

| Command | Result |
|---|---|
| `gradlew.bat --no-daemon :composeApp:tasks --all` | PASS, exit 0 |
| `gradlew.bat --no-daemon :composeApp:compileKotlinDesktop` | PASS, exit 0 (decoded-PCM seek + shuffle/repeat + favorites) |
| `gradlew.bat --no-daemon :composeApp:packageMsi :composeApp:packageExe` | PASS, exit 0 (decoded-PCM seek + shuffle/repeat + favorites) |

## Windows artifacts

- Project output: `composeApp/build/compose/binaries/main/msi/SAMYARPLAYER-0.1.0.msi` (rebuilt; decoded-PCM seek + shuffle/repeat + favorites)
- Project output: `composeApp/build/compose/binaries/main/exe/SAMYARPLAYER-0.1.0.exe` (rebuilt; decoded-PCM seek + shuffle/repeat + favorites)
- Copied installer: `C:\Users\Asus\Downloads\SAMYARPLAYER-0.1.0.msi`
- Copied installer: `C:\Users\Asus\Downloads\SAMYARPLAYER-0.1.0.exe`
- Source archive: `C:\Users\Asus\Downloads\SAMYAR-PLAYER-Premium-UI-Preview.zip` (1,484,452 bytes; decoded-PCM seek + shuffle/repeat sources)

The installer tasks completed successfully and wrote both files. This confirms packaging, not a full manual playback acceptance test. Decoded-PCM seek is a code-level correction for codec skip behavior, but it still needs confirmation against the user's affected audio file and playback device. Shuffle/repeat and favorites compile and are included in the desktop package; audible EQ behavior and smoothness also need real playback checks.

## Android status / blockers

- Android command-line tools have been downloaded and checksum-verified, then extracted to `C:\Android\cmdline-tools\latest`.
- The default Google SDK manifest endpoint was unreachable from the current network.
- Tencent Cloud's Android SDK mirror manifest responded successfully from the user's PC; the SDK Manager displayed a license prompt, which still requires the user's explicit acceptance in the visible PowerShell window.
- Android SDK Platform 36, Platform-Tools, and Build Tools 35.0.0 are not yet verified as installed.
- Android Media3 source has **not** been compiled or tested on a device/emulator.
- The current Android app's background media session/service integration must be verified on-device, including notification permission behavior.

## Not implemented yet

- Persistent database and migrations.
- Favorites and editable/persistent playlists.
- Listening history, play counts, statistics, and offline recommendations.
- LRC lyrics and synchronized lyrics view.
- Android audio-effects equalizer/visualizer integration; desktop DSP is implemented, Android controls remain correctly unavailable until a real Android audio-effects implementation is added.
- Shuffle/repeat settings and persistent queue behavior.
- Optional local Wi-Fi sync.

## 2026-12-11 — expanded feature scope

- Added `FeatureCore.kt` with a shared LRC timestamp parser/active-line lookup, playlist and listening-record models, local statistics/recommendation logic, playback-sync message envelope, and preference model.
- Replaced the short roadmap with the full requested feature scope: lyrics, tags/artwork, codecs, smart playlists/search, statistics, recommendations, themes, EQ presets, sleep timer, crossfade/gapless, mini-player, Android lock-screen controls, shortcuts, backup/restore, SAMYAR Connect, remote control, LAN transfer, shared queue, and paired-device management.
- Added `docs/ANDROID_SDK_SETUP.md` with official Windows download links and exact SDK package IDs/install commands.
- Verified `:composeApp:compileKotlinDesktop` after these changes: PASS, exit 0. One existing deprecation warning remains in `desktopMain/Main.kt` for `painterResource(String)`.
- This is a scope and shared-core foundation update, not a claim that every roadmap feature is already shipped. LAN transport/security, UI wiring, persistent database, Android effects and Android build/device testing remain outstanding.

## 2026-12-11 — verified follow-up

- Added `PlaybackSyncGuard` in `FeatureCore.kt` to validate a single expected session, require monotonically increasing sequence numbers, reject replay/out-of-order messages, validate track IDs and playback positions, and enforce a configurable message timestamp window.
- Added four common unit tests for valid messages, replay/order rejection, session/track validation, invalid positions, and stale/future timestamps.
- Verified `:composeApp:desktopTest :composeApp:compileKotlinDesktop`: PASS, exit 0 (4 tests passed).
- Rebuilt Windows MSI and EXE after the protocol-validation changes: PASS, exit 0. Outputs are `composeApp/build/compose/binaries/main/msi/SAMYARPLAYER-0.1.0.msi` (61,656,821 bytes) and `composeApp/build/compose/binaries/main/exe/SAMYARPLAYER-0.1.0.exe` (62,325,248 bytes).
- The first GitHub Actions run failed because `android-actions/setup-android@v3` attempted to install the removed Android SDK `tools` package. Updated the workflow to `setup-android@v4`, explicitly install `platform-tools`, and install only Platform 36 + Build Tools 36.0.0; also updated checkout/setup-java actions.
- The corrected workflow run is `https://github.com/samyaroprogram/player-samyar/actions/runs/48867128442`; Android SDK setup, component installation, APK compilation, and APK artifact upload all passed. Windows packaging was still running at report time.
- The protocol guard is not a network transport, pairing system, peer authentication, or encryption. SAMYAR Connect remains disabled/unimplemented until secure pairing, authenticated LAN transport, UI, and cross-platform tests exist.

## Repository / publishing

- Git 2.56.1 is installed at `C:\Program Files\Git\cmd\git.exe`; the current tool shell may not refresh PATH, so commands use the absolute executable path.
- Public repository: `https://github.com/samyaroprogram/player-samyar`, branch `main`.
- Initial project commit `40c3d9a` was pushed to `main`; CI correction commit `1723c63` was pushed and triggered workflow run `48867128442`.
- The protocol-validation source/tests, README/roadmap updates, and CI test step described above are included in the next follow-up commit to `main`.

## Honesty note

This working copy is an implementation preview, not a completed/release-certified music player. Only the Windows desktop Kotlin compilation and Windows installer packaging listed above are verified so far. Android and real-audio behavior still require their stated tests.

## 2026-12-12 — Android usability and library refresh update

- Android playback now explicitly sets Media3 playback speed to `1.0x` in the playback service and before loading a track. The actual device audio still needs listening verification because the user's report may also be caused by source audio/device behavior.
- Android library scanning now queries the full MediaStore audio collection without filtering on `IS_MUSIC`, so audio files indexed under Downloads are included even when Android does not classify them as music.
- The app scans automatically when opened after permission is granted. A MediaStore `ContentObserver` debounces new/removed audio changes and refreshes the list while the app is running. The permission callback retries the initial scan after access is granted.
- The MediaStore remains the source of truth: the app does not copy audio into private app storage. The library is reconstructed after restart; newly downloaded audio appears after Android indexes it. A download that Android has not indexed yet cannot be surfaced until the system indexes it or the user refreshes.
- Reworked the Android phone layout: labeled bottom navigation (Home, Library, Favorites, Search, More), compact mobile mini-player, vertical Now Playing layout, compact track rows, mobile home hero, and a More page that exposes Queue, Now Playing, Equalizer and Settings. Desktop layout remains on the wide-screen branch.
- `:composeApp:compileKotlinDesktop :composeApp:desktopTest` passed locally after the shared UI changes. The four existing sync-guard tests passed.
- A local `:composeApp:assembleDebug` attempt could not start because this Windows workspace has no configured Android SDK path (`ANDROID_HOME` / `local.properties`). This is an environment blocker, not a source compile result. A fresh GitHub Actions Android build is required to verify Android-specific source compilation and produce the updated APK.
- Still required: install the fresh APK on the user's phone, compare playback against a known 1.0x player, verify first-run permission and background behavior, inspect the phone layout, and confirm a newly downloaded audio file appears after MediaStore indexes it.

## 2026-12-12 — build correction and platform control wiring

- Android CI initially failed at Kotlin compilation because `MainActivity.onRequestPermissionsResult` used `Array<out String>` instead of the `Array<String>` override signature expected by the current AndroidX activity API. Corrected the signature in commit `0e146f7`.
- Android CI build on commit `0e146f7` passed and uploaded `SAMYAR-PLAYER-Android-APK` (run `48870907547`).
- Wired Android favorites to app-private `SharedPreferences`, and Android shuffle/repeat to the Media3 `MediaController` (`636f4d7`). Android CI build passed again on this source (`48871086037`) and uploaded a fresh APK.
- Persisted selected Windows music-folder roots in the desktop Preferences store (`406ad61`), so the user's selected folders are restored on later launches.
- Verified locally after the desktop folder persistence change: `:composeApp:desktopTest :composeApp:compileKotlinDesktop` PASS; `:composeApp:packageMsi :composeApp:packageExe` PASS.
- Latest local Windows installers copied to `C:\Users\Asus\Downloads\SAMYARPLAYER-0.1.0-406ad61.msi` (61,669,109 bytes) and `C:\Users\Asus\Downloads\SAMYARPLAYER-0.1.0-406ad61.exe` (62,337,536 bytes).
- The latest commit's CI run is `https://github.com/samyaroprogram/player-samyar/actions/runs/48871372934`; Android is green, Windows packaging was still running when this report was updated.
- Remaining major scope: editable/persistent playlists and queue, play history/statistics, lyrics UI/sidecar loading, Android audio effects, and real secure SAMYAR Connect pairing/transport. No claim is made that these are shipped.
