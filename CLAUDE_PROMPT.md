# SAMYAR PLAYER — Implement the actual product, not another mockup

You are the senior Kotlin Multiplatform engineer responsible for turning this repository into a real offline-first Android + Windows music player. The supplied ZIP is only a UI starter. The user explicitly wants the full agreed product scope implemented, not just a logo, documentation, or a demo screen.

## Mandatory first actions
1. Read `PRODUCT_SPEC.md` completely. It is the product source of truth.
2. Inspect every Gradle file, source set, manifest, icon, workflow, and existing screen.
3. Check actual JDK, Gradle wrapper, Android SDK, Windows packaging prerequisites, and network availability.
4. Run the current build before editing and capture the real error/output.
5. Make a staged implementation plan and then execute it. Do not stop after writing a plan.

## Product identity
- Name: SAMYAR PLAYER
- Tagline: Feel Every Beat.
- Android 12+ (min API 31), Windows 10 x64+.
- Keep the supplied logo and all existing branding assets; correctly integrate them in app UI, launcher, splash, and Windows package.
- Premium dark UI with violet/electric-blue accents.

## Required implementation order
### Stage A — Stable foundations
- Fix Gradle/plugin/dependency compatibility based on actual official release information and toolchain.
- Keep KMP source-set boundaries correct.
- Establish domain models, repository interfaces, playback contract, app state, and navigation.
- Remove demo tracks from production data flow.

### Stage B — Real library and playback (highest priority)
- Android MediaStore scanning with correct version-specific permissions.
- Windows user-selected folder scanning with native picker.
- Real metadata and artwork; robust handling of missing/corrupt files.
- Real playback engines on BOTH Android and Windows.
- Android Media3 playback service, media session, notification, audio focus, headset/Bluetooth controls, and background playback.
- Real queue, seek, play/pause, next/previous, shuffle and repeat.
- Wire Now Playing and Mini Player to the same real playback state.
- Do not leave decorative controls that pretend to work.

### Stage C — Persistence and collections
- Local SQLite persistence with migrations.
- Favorites, playlists, queue persistence, history, play counts, settings.
- Search and filters over the real local library.
- Add tests for repository and shared logic.

### Stage D — Audio extras
- Local `.lrc` lyrics parser and synchronized lyrics view.
- Equalizer and visualizer only when actual platform support exists; show unsupported states otherwise.
- Local statistics and explainable offline recommendations.

### Stage E — Optional local network sync
- Only after core playback and persistence are stable.
- Same-Wi-Fi pairing with explicit consent, authenticated/encrypted local connection, no cloud relay.
- Sync metadata/playlists/favorites/settings only; never automatically transfer audio.
- If it cannot be secured and tested, leave it disabled and document that honestly.

## Cost/privacy restrictions
No paid APIs, subscriptions, VPS, hosted backend, cloud database, Firebase, hosted Supabase, cloud storage, mandatory accounts, analytics trackers, third-party music streaming, third-party music downloading, Google Search API, paid lyrics service, or cloud/microphone music recognition. Optional web search may open the system browser only. Core playback must work offline.

## UI requirements
Screens: Home, Library, Search, Playlists, Queue, Now Playing, Lyrics, Statistics, Settings, About. Android uses bottom navigation; Windows uses a responsive sidebar. Include loading/empty/error/permission states. Keep the existing brand style but improve hierarchy, typography, spacing, album art, animation restraint, and accessibility.

## Engineering rules
- Shared domain logic in `commonMain`.
- Android APIs and Media3 only in `androidMain`.
- Windows filesystem/audio APIs only in `desktopMain`.
- No blocking work on UI thread.
- Use lifecycle-safe state and resource cleanup.
- Handle file deletion, permission revocation, unsupported formats, and playback errors.
- Choose a maintained, license-compatible Windows playback engine and document its codecs/runtime/license. Do not claim universal format support without evidence.
- Avoid speculative dependencies; verify versions and licenses.
- Add meaningful unit tests and platform checks.

## Build/CI deliverables
- Fix `.github/workflows/build.yml` so Android and Windows jobs use compatible JDK/toolchains and fail on missing artifacts.
- Build Android debug APK.
- Build Windows x64 distribution and MSI/EXE where runner prerequisites permit.
- Run tests.
- Verify artifact files exist and are non-empty.
- Produce `BUILD_REPORT.md` with environment, commit, commands, exit codes, tests, artifacts, and known limitations.
- Produce a final ZIP of the complete source project.

## Critical honesty rule
Never claim that code is implemented because a screen exists. Never claim a build/test passed without actual command output and artifact verification. If blocked, report the exact blocker, complete independent work, and provide reproducible next steps.

## Final response format
Report each feature as one of: IMPLEMENTED AND TESTED, IMPLEMENTED BUT NOT VERIFIED, NOT IMPLEMENTED, BLOCKED. Include exact build results and artifact paths. Do not call the project complete while real playback on either platform is missing.
