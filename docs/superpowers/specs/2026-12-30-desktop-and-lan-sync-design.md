# PixelPlayer Extended — Desktop & LAN Sync Design

Date: 2026-12-30
Status: Approved (executing Stage 1)

## Intent & Why
Bring **PixelPlayer Extended** to Linux desktop (primary environment: CachyOS / Hyprland, ready for cross-platform packaging later) with the same Material 3 Expressive visual identity, dynamic album-art palettes, hybrid Google Sans Flex + Nunito Cyrillic typography, 6-source word-synced lyrics, local offline romanization, and Gemini AI translation — plus seamless bidirectional LAN synchronization with Android so changes made on one device appear on the other when both are on the same home Wi-Fi.

## Goals
1. **Desktop Player (`:desktop`)**:
   - Native Linux audio playback via `libmpv.so.2` (PipeWire, FLAC/Hi-Res, gapless, 10-band parametric EQ via `lavfi`).
   - Linux MPRIS v2 integration over session D-Bus (`playerctl`, media keys, Waybar).
   - SQLite persistence (`~/.local/share/pixelplayer-extended/pixelplayer.db`, WAL mode) and fast local scanner (`~/Music/PixelLibrary` by default, configurable folders, sidecar `.lrc`/`.ttml`, embedded art cache, `ffmpeg` waveform peaks).
   - Feature parity on lyrics: 6 online providers (`LRCLIB`, `Better Lyrics`, `LyricsPlus`, `Binimum`, `LRCMUX`, `Apple Music · Paxsenix`), Enhanced LRC / TTML word-by-word parsing with backing vocals & duets, CJK & punctuation clustering, Skia blur, smooth uninterrupted scroll, Gemini AI translation (presets + custom model, thinking level, Google Search, optional audio upload, target language, regenerate / hide / delete-only), and offline romanization (Kuromoji, Pinyin4j, Hangul).
   - Adaptive 3-pane Material 3 Expressive UI tailored for Hyprland tiling and mouse/keyboard control, plus smooth split-screen immersive fullscreen lyrics (`F`).
2. **Shared Sync Protocol (`:sync-protocol`)**:
   - Pure Kotlin/JVM library (`JVM_21`) with `@Serializable` wire models and deterministic bidirectional diff planner (`SyncDiffPlanner`) for Stage 2.
3. **Android Intact**:
   - `:app` compiles cleanly without regressions throughout Stage 1.

## Non-Goals (Stage 1)
- Cloud / central server relays or accounts.
- DeezLoad / TDLib integration on `master`.
- Windows / macOS installers (kept architecture-ready via Compose Multiplatform).
- Live network transport implementation for LAN sync (scheduled immediately in Stage 2 after Stage 1 is usable).

## Anti-Goals
- Duplicating sync protocol or lyrics/Gemini logic in two languages.
- WebKitGTK blur lag/artifacts on Wayland/Hyprland.
- Breaking Android CI or introducing `android.*` dependencies into `:sync-protocol` / `:desktop`.

## Approaches Considered
- **A. Compose Desktop (Kotlin + Skia) + `libmpv` + shared Kotlin modules (`:sync-protocol`, `:desktop`) [Selected]**
  - Single language and toolchain alongside `:app`, GPU-rendered Compose matching Android springs/word-highlight/blur, native `libmpv`/PipeWire audio, clean MPRIS D-Bus, and trivial future sharing of `:sync-protocol` with `:app`.
  - Trade-off: ~150–250 MB JVM/Skia RAM, ~1 s startup.
- **B. Tauri v2 (Rust + Web/React + WebKitGTK)**
  - Smaller binary and lower RAM, but requires rewriting and maintaining lyrics/Gemini/TTML/romanization/sync twice and suffers from WebKitGTK blur quirks on Hyprland.
- **C. Pure Rust native GUI**
  - Lowest footprint, but prohibitive cost to rebuild M3 Expressive components and word-synced lyrics choreography from scratch.

## Stage 1 Architecture
- `:sync-protocol` (`com.pixel.player.sync`) — wire DTOs (`SyncManifest`, `SyncedTrackMeta`, `SyncedLyricsRecord`, `SyncedPlaylist`, `SyncedFavorite`, `SyncedPlayEvent`, `SyncedSettings`, `PlaybackHandoffState`, `SyncTombstone`, `SyncPlan`) and pure `SyncDiffPlanner`.
- `:desktop` (`com.pixel.player.desktop`):
  - `audio/MpvAudioEngine.kt` — JNA binding to `libc.setlocale(LC_NUMERIC, "C")` + `libmpv`.
  - `linux/MprisController.kt` — `dbus-java` MPRIS2 service at `/org/mpris/MediaPlayer2`.
  - `data/DesktopDatabase.kt` — SQLite WAL store.
  - `data/DesktopLibraryScanner.kt` — `jaudiotagger` metadata/art/lyrics scanner + `ffmpeg` waveform peaks.
  - `lyrics/*` — 6-provider client, Enhanced LRC/TTML parser, Gemini client, local romanizer.
  - `state/DesktopPlayerController.kt` — single reactive state coordinator.
  - `ui/*` — M3 Expressive dynamic palette theme, hybrid fonts, adaptive 3-pane shell, screens, word-synced lyrics & immersive fullscreen, keyboard shortcuts.

## Stage 2 Architecture (LAN Sync)
- mDNS/NSD discovery (`_pixelplayer-sync._tcp.local.`) on home Wi-Fi.
- One-time 6-digit PIN / QR pairing issuing a shared bearer token over Ktor HTTP/WS.
- Bidirectional incremental sync driven by `SyncDiffPlanner` (audio files by SHA-256 hash, lyrics/translations, playlists, favorites, play history, settings, safe-delete toggle default `false`).
- Live playback handoff (track, queue, position, shuffle, repeat).

## Packaging & Launch (Linux)
- Gradle `:desktop:installDist`, user wrapper `~/.local/bin/pixelplayer-extended`, desktop entry `~/.local/share/applications/pixelplayer-extended.desktop`, and 512×512 PNG icon `~/.local/share/icons/hicolor/512x512/apps/pixelplayer-extended.png`.
