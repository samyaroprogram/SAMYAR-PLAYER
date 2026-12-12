# SAMYAR PLAYER — Local Build Report

**Report date:** 2026-12-12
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

- SQLDelight/SQLite schema, migrations, backup/restore and repository-level database tests (current local persistence uses platform preferences).
- Duplicate/import/export/merge playlist workflows and adding arbitrary non-current tracks directly into an existing playlist.
- Recently played/top artists and configurable-period statistics; current history records sessions after a 10-second listening threshold.
- Full metadata/tag/artwork support and additional codecs beyond the currently documented Windows decoder set.
- Crossfade, gapless playback, sleep timer, persistent shuffle/repeat settings and smart filters.
- SAMYAR Connect mDNS/QR discovery, persistent peer list/revocation, and shared library/queue/playlist synchronization. Two-device audio transfer and drift-correction acceptance tests remain outstanding.
- Two-device Android/Windows LAN security, firewall and end-to-end acceptance tests.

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
- At the time of this earlier report, the remaining scope included playlists/queue, history, lyrics, Android effects and LAN pairing. The later implementation pass and its still-open acceptance items are recorded in the dated section below.

## 2026-12-12 — core feature implementation pass

- Added `LocalDataCodec` and common tests for UTF-8-safe playlist/history persistence, LRC parsing/active-line selection and listening-stat aggregation.
- Added platform persistence APIs for playlists, queue IDs and listening history. Android uses `SharedPreferences`; Windows uses `java.util.prefs` with chunked values to stay below the Preferences per-value size limit. Existing Windows favorite IDs and selected music roots also use chunked persistence.
- Added shared Playlists, Queue, Listening Stats and Lyrics pages. Playlists support create, inline rename, duplicate, delete, play, add/remove the current track and reorder tracks. Queue supports restore, add all library, remove, reorder and clear.
- Added playback history tracking on Windows UI and Android `PlaybackService`, including background listening. Sessions are counted only after at least 10 seconds of audible playback.
- Added same-folder `.lrc` lookup on Windows and Android MediaStore Files lookup, plus synchronized active-line highlighting in the shared Lyrics page. Android MediaStore access still needs device verification.
- Added EQ presets and persisted custom gains/enabled state. Windows uses the existing 5-band PCM DSP. Android now attaches the native `android.media.audiofx.Equalizer` to ExoPlayer's audio session when that effect is available; actual device support and sound quality are not yet verified.
- Implemented SAMYAR Connect remote-control transport in both Android and desktop source sets: one private IPv4 LAN peer, manual host IP, ephemeral P-256 ECDH, six-digit short-authentication-string comparison, confirmation on both devices, directional AES-GCM encryption keys, HMAC-SHA256 frame authentication, strict command allowlist, monotonic sequence/replay checks, 4 KiB frame cap, timeouts and same-subnet checks. UI exposes host/client, confirmation, disconnect and remote play/pause/seek/next/previous. It does not transfer audio or synchronize libraries/queues; no mDNS/QR discovery or persistent peer list is included.
- Added Android `INTERNET` and `ACCESS_NETWORK_STATE` manifest permissions for the LAN transport, plus `MODIFY_AUDIO_SETTINGS` for the audio effect.
- Latest local validation after the shared UI, persistence and platform changes: `:composeApp:desktopTest :composeApp:compileKotlinDesktop` PASS. `git diff --check` PASS. The only compiler warning observed is the existing deprecated `painterResource(String)` call in `desktopMain/Main.kt`.
- Windows packaging after this feature pass: `:composeApp:packageMsi :composeApp:packageExe` PASS. Verified copied outputs: `C:\Users\Asus\Downloads\SAMYARPLAYER-0.1.0-FEATURES.msi` (61,820,663 bytes) and `C:\Users\Asus\Downloads\SAMYARPLAYER-0.1.0-FEATURES.exe` (62,489,088 bytes).
- Android-specific compilation cannot run in this Windows workspace because no Android SDK path is configured. A new GitHub Actions run on the pushed commit is required to verify Android source/API compatibility and build the APK. No real phone or two-device LAN test has been performed.
- After replacing the unavailable `AudioListener` API with Media3 `AnalyticsListener`, Android Kotlin compilation and APK packaging passed in GitHub Actions run `48876275436` on commit `fdb3cc5`. The uploaded artifact is `SAMYAR-PLAYER-Android-APK` (12,521,597 bytes; artifact expires 2026-12-25). This verifies the APK build, not real-device playback/equalizer behavior.
- The Connect transport encrypts/authenticates frames in source, but it has not received an independent security review or cross-platform integration test; do not treat it as release-certified.


## 2026-12-12 ? SAMYAR Connect audio sharing and synchronized playback

- Added explicit user-triggered audio transfer to the already paired, encrypted LAN connection. Audio is never transferred automatically; the user must press **Share current track with other device**.
- Added bounded encrypted transfer frames with ordered sequence validation, a 50 MB maximum, SHA-256 verification at sender and receiver, and per-platform storage/import. Windows-supported shared formats are MP3, WAV, AIFF, AIF and AU.
- The receiving device imports and starts the shared track at the sender's reported position/state. Local playback controls on either device are forwarded while the shared track is active. The host sends a position heartbeat approximately every second; the peer corrects drift when it exceeds 180 ms.
- Updated Android `versionCode` to 3 / `versionName` to 0.2.0 and Windows package version to 0.2.0.
- Verified locally after the implementation: `:composeApp:desktopTest :composeApp:compileKotlinDesktop :composeApp:packageMsi :composeApp:packageExe` PASS, exit 0. All eight common tests passed (4 feature-core tests and 4 sync-guard tests). One pre-existing Compose `painterResource(String)` deprecation warning remains.
- Verified Windows installers: `composeApp/build/compose/binaries/main/msi/SAMYARPLAYER-0.2.0.msi` (61,849,335 bytes) and `composeApp/build/compose/binaries/main/exe/SAMYARPLAYER-0.2.0.exe` (62,517,760 bytes).
- Android build could not be run locally because this Windows workspace has no Android SDK installation or `ANDROID_HOME` / `sdk.dir`. GitHub Actions Android build is required to verify Android source compilation and produce the APK.
- Not yet verified: transfer between the actual Android phone and Windows PC, real audio output on both devices, firewall behavior, file-format compatibility on the user's particular audio file, and measured sync drift. Do not describe this feature as device-tested until that acceptance test passes.


## 2026-12-12 ? 0.2.0 CI and release verification

- GitHub Actions tag run `48958965796` completed successfully for commit `2a0b2e736d56fcbfddf57a7e5c57552bbd085d14`: Android debug APK build/upload, Windows desktop tests, Windows MSI/EXE packaging/upload, and GitHub Release publication all passed.
- Release: https://github.com/samyaroprogram/SAMYAR-PLAYER/releases/tag/v0.2.0
- Published assets (verified from the release): `composeApp-debug.apk` (34,212,826 bytes), `SAMYARPLAYER-0.2.0.msi` (59,559,704 bytes), and `SAMYARPLAYER-0.2.0.exe` (60,196,352 bytes).
- This confirms source compilation and packaging on both platforms. It does not replace the required manual test between the user's Android phone and Windows PC; sync accuracy, actual audio output, and firewall behavior remain unverified on those devices.
