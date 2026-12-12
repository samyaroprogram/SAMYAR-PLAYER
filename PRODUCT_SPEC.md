# SAMYAR PLAYER — Product & Engineering Specification

**Tagline:** Feel Every Beat.  
**Platforms:** Android 12+ (API 31+) and Windows 10 64-bit+  
**Product principle:** Local-first, offline-capable, no mandatory account or hosted backend.

This document is the source of truth for implementation. A screen or button is not a feature until it is wired to real state and its behavior is tested.

## Current implementation snapshot — 2026-12-12

- The shared app now has persistent local playlists, an editable queue, favorites, listening-session history/statistics, an LRC lyrics screen and EQ presets. Android uses SharedPreferences; Windows uses chunked Java Preferences. The specified SQLDelight/SQLite schema, migrations, backup/restore and repository layer remain outstanding.
- Windows has a real 5-band PCM EQ. Android has a native audio-session `Equalizer` bridge, but support varies by device and needs real-phone verification.
- SAMYAR Connect supports manual-IP host/client pairing and remote play/pause/seek/next/previous over a private IPv4 subnet. It uses ephemeral P-256 ECDH, a six-digit SAS confirmed on both sides, directional AES-GCM keys, HMAC-SHA256 frame authentication and replay checks. The current development branch adds explicit, user-triggered transfer of one selected audio file (up to 50 MB) and host-led playback-position correction. Library/queue/playlist sync, mDNS/QR discovery, and persistent peer identities remain outstanding. Two-device transfer and sync QA are still required.
- Desktop shared-code compilation/tests and the Android CI APK build pass. Phone QA, plus two-device LAN integration/security review, remain release gates. See `BUILD_REPORT.md` and `docs/ROADMAP.md` for the exact state.

## 1. Brand and experience
- Keep the supplied original SAMYAR PLAYER logo and icon assets. Use them in Android launcher, Windows installer/executable, splash, and in-app brand header.
- Premium dark UI with restrained violet/electric-blue accents; accessible contrast and scalable layouts.
- Android: bottom navigation, mini-player, full Now Playing screen, system back behavior.
- Windows: sidebar, resizable main view, mini-player, keyboard/mouse support.
- Required screens: Home, Library, Search, Playlists, Queue, Now Playing, Lyrics, Statistics, Settings, About.
- Include proper loading, empty, permission-denied, unsupported-file, and error states. No fake/demo tracks in production library.

## 2. Local library
### Android
- Index audio through MediaStore using the least-privilege media permissions appropriate to Android version (READ_MEDIA_AUDIO on Android 13+, legacy read permission only where required).
- Request permission contextually. Handle denial and permanent denial gracefully.
- Read title, artist, album, duration, MIME type, album art URI, and stable content URI.
- Refresh/rescan without duplicating entries. Handle removed or inaccessible files.
- Do not request MANAGE_EXTERNAL_STORAGE.

### Windows
- Let the user choose one or more music folders with a native folder picker; remember chosen locations locally.
- Scan supported audio formats recursively with cancellation/progress and error handling.
- Never scan the entire drive without explicit user selection.
- Store canonical file paths and revalidate missing files.

### Common library behavior
- Views: All Songs, Albums, Artists, Folders, Recently Added.
- Sort by title, artist, album, date added, duration; ascending/descending.
- Search local indexed metadata instantly; support empty and no-results states.
- Deduplicate by stable platform media identity/path, not title alone.

## 3. Real audio playback (core release blocker)
- Real playback on both platforms; remove all fake play buttons and hard-coded demo progress.
- Android: AndroidX Media3 ExoPlayer, MediaSessionService/MediaSession, notification controls, headset/Bluetooth/system media controls, audio focus, noisy-audio handling, foreground playback service, lifecycle-safe release.
- Windows: choose and document a maintained, license-compatible local playback engine that supports the advertised formats. Do not silently rely on Android Media3 or assume Java Sound supports every codec. Package all required runtime components.
- Shared playback contract: load, play, pause, seek, next, previous, current item, playback state, position/duration, volume where supported, error state.
- Queue: add next, add to end, remove, reorder, clear; persist queue when reasonable.
- Shuffle on/off; repeat off/all/one; previous-track behavior based on elapsed playback.
- Seek bar must reflect actual playback position and allow seeking.
- Handle corrupt, unsupported, missing, and permission-revoked files without crashing.
- Gapless/crossfade are optional future enhancements, not claims for v1.

## 4. Collections and persistence
- Use a local database (SQLDelight or another well-supported KMP-compatible SQLite layer; justify the choice and verify current compatibility).
- Persist favorites, playlists, playlist order, play history, play counts, last played, settings, and local device pairing records.
- Playlist operations: create, rename, delete, add/remove/reorder tracks, duplicate playlist, empty playlist state.
- Favorites toggle from track rows and Now Playing.
- Database migrations and repository tests are required. No cloud database.

## 5. Now Playing and audio experience
- Album artwork (actual local artwork when available, elegant fallback otherwise).
- Track title, artist, album, elapsed/remaining time, seek bar, queue access, favorite, shuffle, repeat, previous/play-pause/next.
- Mini-player synchronized with the same playback state.
- Lyrics panel supports local `.lrc` sidecar files and timestamp synchronization. Missing lyrics should show a clear empty state. No paid lyrics API or scraping.
- Equalizer: expose only platform-supported controls. Android may use an audio-session/equalizer API when available; Windows must use a real supported DSP/equalizer implementation. If unavailable, clearly show unsupported status rather than fake sliders.
- Visualizer: use real playback/audio data only where permitted and supported. No microphone capture. Provide a graceful unsupported/disabled state.

## 6. History, statistics, and offline recommendations
- Record play events locally; define a meaningful play threshold to avoid counting accidental taps.
- Statistics: total plays, listening time, most played tracks/artists, recently played, top tracks over configurable periods.
- Recommendations are transparent local heuristics using play counts, favorites, recency, and artist/album similarity. No AI API, cloud profile, or unexplained claims.

## 7. Search and online policy
- Local search is first-class and works offline.
- Optional web search opens the user's query in the system browser. Do not scrape sites, bypass access controls, download third-party music, or use Google Search API.
- No third-party streaming service integration.
- Music recognition by microphone/cloud (AudD, ACRCloud, or similar) is explicitly out of v1 scope.
- No paid API, subscription, VPS, hosted backend, Firebase, hosted Supabase, cloud storage, cloud sync, mandatory login, or analytics tracker.

## 8. Local Wi-Fi synchronization (optional, after core player)
- Explicit opt-in and device pairing on the same local network only. Audio sharing requires a separate explicit Share current track action.
- Sync playback state and allow audio transfer only after an explicit user action on the paired session. Never transfer audio automatically. Audio payloads remain on the private LAN and use the authenticated/encrypted session; enforce a conservative size limit and verify a SHA-256 fingerprint before saving.
- No cloud relay, public internet listener, port-forwarding instructions, or hosted server.
- Use short-lived pairing token/QR or equivalent authenticated pairing, encrypted transport where feasible, confirmation on both devices, replay protection, and clear stop/disconnect controls.
- Handle duplicate/conflicting edits with deterministic conflict rules and user-visible results.
- If secure implementation cannot be completed and tested, keep this feature disabled and document it as not shipped.

## 9. Architecture
- Kotlin Multiplatform + Compose Multiplatform.
- `commonMain`: domain models, use cases, repository interfaces, shared state, queue logic, LRC parser, recommendation logic, validation.
- `androidMain`: MediaStore, Android permissions, Media3 playback/session/service, Android audio effects.
- `desktopMain`: Windows folder picker, filesystem scanner, desktop playback engine, desktop packaging integrations.
- Never put Android APIs/dependencies in commonMain or desktopMain.
- Keep platform-specific playback behind a common interface; do not force a fake common implementation.
- Coroutines/Flow for asynchronous work; no disk scanning or metadata parsing on UI thread.
- Keep dependency count low and document licenses.

## 10. Quality and acceptance criteria
A feature is done only when:
1. Its UI action is connected to real implementation/state.
2. Loading, empty, failure, and permission states are handled.
3. Tests cover shared logic and edge cases.
4. Platform behavior is manually or automatically verified where possible.
5. Documentation reflects actual status.

Minimum acceptance tests:
- Scan an empty library and a library containing supported audio.
- Deny media/folder permission and recover after granting it.
- Play, pause, seek, next, previous, shuffle, repeat, and queue operations on both platforms.
- Background Android playback and notification/system controls.
- Create/reopen/edit playlists after app restart.
- Favorite/unfavorite and verify persistence.
- Search by title/artist/album and handle no results.
- Parse LRC timestamps and update active line.
- Missing/deleted/corrupt track does not crash playback.
- Stats update only after defined play threshold.
- Offline core remains usable with network disabled.

## 11. Build and release
- Android debug APK must build with JDK 17 and Android SDK configured; minimum API 31.
- Windows x64 app and installer (MSI/EXE as supported) must build on Windows runner.
- CI must upload artifacts and fail if expected outputs are missing.
- Record exact commit, tool versions, commands, build results, tests, and artifact paths in `BUILD_REPORT.md`.
- Never label a build successful unless the process exits 0 and artifacts are verified.

## 12. Explicitly out of scope for v1
- Cloud sync or hosted backend.
- Paid services/APIs.
- Streaming catalog or third-party music downloads.
- Cloud/microphone music recognition.
- Mandatory accounts.
- Fake equalizer/visualizer/lyrics controls.
