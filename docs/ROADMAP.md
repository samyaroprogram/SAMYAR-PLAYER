# SAMYAR PLAYER — Complete Feature Roadmap

All items below are in the requested product scope. A checked box means the feature is implemented and verified; planned or partially wired features stay unchecked.

## Core player and library
- [x] Kotlin Multiplatform project, shared player contract, Windows and Android platform adapters
- [x] Real local library scan and playback integrations (Windows build verified; Android build/device test pending)
- [x] Android automatic MediaStore rescan on launch and on indexed audio changes (fresh CI/device verification pending)
- [x] Desktop shuffle, repeat modes, favorites, 5-band PCM equalizer and PCM visualizer (manual audio QA pending)
- [ ] Complete metadata tags and embedded album-art reading on both platforms
- [ ] More codecs: FLAC, OGG, M4A/AAC, ALAC where a maintained decoder is available
- [ ] Smart search, filters, sorting, albums, artists, folders and recently added views
- [ ] Editable playlists: create, rename, delete, reorder, duplicate and persistent queue
- [x] Local favorites persistence on both platforms
- [x] Persist selected Windows music folders between launches

## Lyrics and listening experience
- [x] Shared timestamped LRC parser and active-line lookup foundation
- [ ] Lyrics screen, sidecar `.lrc` discovery and synchronized highlighting
- [ ] Android platform-supported equalizer and playback-data visualizer
- [ ] EQ presets and save/restore custom presets
- [ ] Crossfade and gapless playback where the platform engine supports them
- [ ] Sleep timer with stop-at-end-of-track option
- [ ] Listening history, play counts, listening-time statistics and top tracks/artists
- [ ] Explainable offline recommendations based on favorites, play counts and recency
- [ ] Theme selection and persistent appearance settings

## SAMYAR Connect — local network only
- [x] Shared playback-sync message model plus per-session input validation and replay-sequence guard (unit tested; not network authentication or transport)
- [ ] Explicit pairing with confirmation on both devices and short-lived pairing codes/QR
- [ ] Windows and Android can each act as host or listener
- [ ] Synchronized play, pause, track changes and seek with drift correction
- [ ] Remote-control mode for controlling another paired device
- [ ] LAN-only audio file transfer with explicit per-transfer approval
- [ ] Shared queue and optional metadata/playlist/favorites sync
- [ ] Connected-device list, revoke pairing, stop session and disconnect controls
- [ ] Authenticated encrypted transport, replay protection, local-network boundary checks and security tests
- [ ] Do not enable network sharing in release builds until the security and two-device tests pass

## Platform polish
- [ ] Windows compact mini-player / always-on-top mode
- [ ] Android lock-screen, notification, headset and Bluetooth controls verified on device
- [ ] Keyboard shortcuts and media-key support on Windows
- [ ] Local backup and restore for playlists, favorites, settings and history
- [x] Responsive Android phone navigation, compact library rows, mobile Now Playing and More tools page (device visual QA pending)

## Build and release
- [x] Windows x64 MSI/EXE packaging (build verified; real playback acceptance still pending)
- [ ] Android debug APK build and install verification
- [ ] Unit tests for LRC, recommendations, playlist operations and sync protocol
- [ ] LAN integration tests across Windows/Android devices
- [ ] Accessibility, error-state, permission and offline acceptance tests
- [ ] Final source archive and release notes

## Product constraints
- No mandatory account, paid API, subscription, VPS, hosted backend, cloud relay or cloud database.
- Core library and playback remain offline-first.
- No third-party music downloads or streaming-catalog integration.
- LAN features require explicit consent and authenticated pairing; no public listener or port-forwarding.
- Unsupported platform audio effects must be reported honestly rather than represented by fake controls.
