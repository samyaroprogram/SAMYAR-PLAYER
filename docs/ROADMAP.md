# SAMYAR PLAYER — Complete Feature Roadmap

All items below are in the requested product scope. A checked box means the feature is implemented and verified; planned or partially wired features stay unchecked.

## Core player and library
- [x] Kotlin Multiplatform project, shared player contract, Windows and Android platform adapters
- [x] Real local library scan and playback integrations (Windows build verified; Android build/device test pending)
- [x] Android automatic MediaStore rescan on launch and on indexed audio changes (fresh CI/device verification pending)
- [x] Desktop shuffle/repeat modes and preferences, favorites, 5-band PCM equalizer and PCM visualizer (manual audio QA pending)
- [x] Android shuffle/repeat modes and preferences; native Equalizer bridge added (real-device support/audio QA pending)
- [ ] Complete metadata tags and embedded album-art reading on both platforms
- [ ] More codecs: FLAC, OGG, M4A/AAC, ALAC where a maintained decoder is available
- [ ] Smart search, filters, sorting, albums, artists, folders and recently added views
- [x] Persistent editable queue: restore order, add all library tracks, remove, reorder and clear
- [x] Playlist create, rename, delete, duplicate, play, add/remove current track and reorder tracks
- [x] Local favorites persistence on both platforms
- [x] Persist selected Windows music folders between launches

## Lyrics and listening experience
- [x] Shared timestamped LRC parser and active-line lookup foundation
- [ ] Lyrics screen, sidecar `.lrc` discovery and synchronized highlighting (implemented in source; Android/Windows file acceptance still pending)
- [ ] Android platform-supported equalizer and playback-data visualizer (native audio-session Equalizer bridge added; real-device support/quality pending)
- [x] EQ presets and save/restore custom gains on both platform adapters
- [ ] Crossfade and gapless playback where the platform engine supports them
- [ ] Sleep timer with stop-at-end-of-track option
- [ ] Listening history, play-session counts, listening-time statistics and top tracks (wired with a 10-second threshold; persistence/background acceptance pending)
- [ ] Explainable offline recommendations based on favorites, play counts and recency
- [ ] Theme selection and persistent appearance settings

## SAMYAR Connect — local network only
- [x] Shared playback-sync model and validation/replay guard (unit tested)
- [x] Explicit pairing confirmation on both devices using a six-digit short-authentication string derived from ephemeral P-256 ECDH
- [x] Windows and Android can each act as host or client on a private IPv4 subnet (manual IP entry; no discovery yet)
- [x] Host-led playback-position synchronization with a one-second heartbeat and drift correction (two-device timing QA pending)
- [x] Remote-control mode for play, pause, seek, next and previous on the paired device's current queue
- [x] LAN-only audio file transfer after an explicit Share current track action; SHA-256 verified, 50 MB maximum
- [ ] Shared queue and optional metadata/playlist/favorites sync
- [ ] Connected-device list, revoke pairing, stop session and disconnect controls
- [x] Directional AES-GCM encryption + HMAC-SHA256 authentication, sequence/replay checks, bounded frames and private-subnet checks implemented in the transport
- [ ] Two-device Android/Windows integration, firewall and security review tests; do not treat LAN transport as release-certified until these pass
- [ ] mDNS/QR discovery, persistent peer list/revocation and shared queue/metadata sync

## Platform polish
- [ ] Windows compact mini-player / always-on-top mode
- [ ] Android lock-screen, notification, headset and Bluetooth controls verified on device
- [ ] Keyboard shortcuts and media-key support on Windows
- [ ] Local backup and restore for playlists, favorites, settings and history
- [x] Responsive Android phone navigation, compact library rows, mobile Now Playing and More tools page (device visual QA pending)

## Build and release
- [x] Windows x64 MSI/EXE packaging (build verified; real playback acceptance still pending)
- [ ] Android debug APK build and install verification for the current feature set
- [x] Unit tests for LRC parsing, playlist/history codecs, listening stats and sync guard
- [ ] LAN integration tests across Windows/Android devices
- [ ] Accessibility, error-state, permission and offline acceptance tests
- [ ] Final source archive and release notes

## Product constraints
- No mandatory account, paid API, subscription, VPS, hosted backend, cloud relay or cloud database.
- Core library and playback remain offline-first.
- No third-party music downloads or streaming-catalog integration.
- LAN features require explicit consent and authenticated pairing; no public listener or port-forwarding.
- Unsupported platform audio effects must be reported honestly rather than represented by fake controls.
