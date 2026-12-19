<div align="center">
  <img src="./app/src/main/res/drawable/vplus.webp" width="100" alt="Moonlight V+ Logo">

  # Moonlight V+

  [![GitHub Release](https://img.shields.io/github/v/release/MoonofBridge24/moonlight-vplus?label=latest&style=flat-square)](https://github.com/MoonofBridge24/moonlight-vplus/releases/latest)
  [![Android](https://img.shields.io/badge/Android-5.0+-34A853?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions)
  [![License](https://img.shields.io/badge/license-GPL%20v3-EF9421?style=flat-square)](LICENSE.txt)
  [![GitHub Stars](https://img.shields.io/github/stars/MoonofBridge24/moonlight-vplus?style=flat-square)](https://github.com/MoonofBridge24/moonlight-vplus/stargazers)
  [![Downloads](https://img.shields.io/github/downloads/MoonofBridge24/moonlight-vplus/total?style=flat-square&color=blue)](https://github.com/MoonofBridge24/moonlight-vplus/releases)

  **An enhanced Android game streaming client based on [Moonlight](https://github.com/moonlight-stream/moonlight-android)**

  English | [中文](README.md)

  <a href="./assets/readme/moonlight-vplus-promo.mp4">
    <img src="./assets/readme/moonlight-vplus-promo.gif" width="800" alt="Moonlight V+: app launch, game library, and game preview">
  </a>
  <br/>
  <sub>Launch → Library → Connect → Game preview · Click for the high-quality video</sub>
  <br/>
  <sub>Android UI recording composited with the official No Man's Sky trailer. <a href="./assets/readme/README.md">Media credits</a></sub>
</div>

---

## What's Different from Upstream Moonlight

Moonlight V+ extends [moonlight-android](https://github.com/moonlight-stream/moonlight-android) with a wide range of enhancements while maintaining full compatibility with the upstream streaming protocol.

| Category | Feature | Description | Since |
|----------|---------|-------------|:-----:|
| **Streaming** | Ultra-high refresh rate | Unlock 144 / 165 Hz, up to 800 Mbps bitrate | |
| | HDR / HLG | Auto-load device-specific HDR calibration profiles, HLG support | `12.6.6` |
| | Custom resolution | Arbitrary resolution, aspect ratio, and asymmetric resolution | |
| | Multi-scene presets | Save and switch streaming configs per game with one tap | `12.3` |
| **Input** | Custom on-screen keys | Drag / resize / hide buttons; combos, turbo fire, gamepad aiming | `12.3.3` |
| | Multi-profile | Multiple key layouts with real-time profile switching | |
| | Wheel pad | Radial menu sectors with custom key bindings | `12.3.7` |
| | Enhanced touch | Stylus, pen, multi-touch, and trackpad mode | `12.3.10` |
| | Motion assist | Gyroscope aim / look with adjustable sensitivity | `12.3.3` |
| | Multi-gamepad | Auto-detect Xbox / PS / Switch / third-party controllers | `12.5.3` |
| | Local mouse capture | Mouse mode avoids system back gestures and the notification shade; toggle with `Ctrl+Alt+Shift+L` | `12.19.3` |
| | Three-finger pan / zoom | Off by default; pan and zoom the streamed picture, including zoom-out and panning off-screen, reset from the menu | `12.19.3` |
| **UI** | App desktop polish | Thumbnail backgrounds, custom sorting | |
| | Action cards | Quick-access shortcuts, commands, and performance panels | |
| | Live bitrate tuning | Adjust bitrate from the in-stream menu without disconnecting | `12.3.10` |
| | Settings search | Filter settings by keyword | `12.19.3` |
| | Floating ball | Gesture-based shortcut bubble | `12.7.3` |
| | QR pairing | Scan QR code to pair with host | `12.7.4` |
| **Streaming+** | External display | One-tap secondary screen with rotation sync | `12.6.5` |
| | Keep-alive | Switch apps without tearing down the stream | `12.6.6` |
| | Multi-screen select | Choose which host screen to stream | `12.5.0` |
| **Monitoring** | Performance overlay | FPS, 1% low FPS, bitrate, latency, packet loss, etc. | `12.4.1` |
| **Audio** | Mic redirect | Remote voice chat (requires Foundation Sunshine) | `12.3.12` |
| | 7.1.4 surround | Atmos spatial audio support | `12.7.4` |
| | Audio vibration | Real-time bass energy drives haptic feedback (device / gamepad / both) | `12.7.0` |
| | | Three scene modes: Game (sustained rumble), Music (beat pulses), Auto | |

To choose a feature by what you want to do, see the [Moonlight V+ feature guide](docs/VPLUS_FEATURES_EN.md): Crown profiles, Foundation Sunshine actions, displays, haptics, and frame generation.

## Changes in This Fork

This repository is a personal fork of [upstream Moonlight V+](https://github.com/qiin2333/moonlight-vplus). On top of upstream it adds (from `12.18.1`). Please report issues for this fork in [this repository](https://github.com/MoonofBridge24/moonlight-vplus/issues) rather than upstream:

| Category | Feature | Description |
|----------|---------|-------------|
| **Crown** | Visibility toggle key | One on-screen key shows/hides a chosen set of keys, with select-all / clear-all and include-or-exclude list semantics |
| | Smart hide | Shows/hides chosen keys automatically from the host mouse lock state, with two switchable candidate sets |
| **Input** | Smart mouse mode | Switches to the trackpad low-latency local cursor while the mouse is locked and back to external-mouse behaviour on unlock, re-armed by watching the lock state (toggle in the in-stream V+ menu) |
| | Look and cursor fixes | Trackpad / local-cursor input can rotate the view while the mouse is captured; the cursor no longer jumps to a screen corner after unlock; the local cursor layer now sits above video and below the on-screen keys and crown config page |
| **Theme** | Accent follows the theme | Dialogs, settings, pressed states and on-accent text now follow the theme accent and text colours instead of a hard-coded brand pink |
| | Add-address form | The form is no longer covered by the keyboard (standalone change) |

To avoid clashing with upstream, this fork's release package is `com.limelight.moonofbridge` (upstream uses `com.limelight.qiin`), so both can be installed side by side; the debug package stays `com.limelight.vplus_debug`.

## Changelog

**12.19.3**

- **Upstream sync**: merged upstream Moonlight V+ up to `e6907e25` (35 commits across 12.18.1 → 12.18.18)
- **Input**: local mouse capture (mouse mode no longer triggers back gestures or the notification shade; toggle with `Ctrl+Alt+Shift+L`); new three-finger pan / zoom gesture (off by default, supports zoom-out, panning off-screen and a menu reset); larger edge touch targets on the streamed picture; automatic keyboard capture path, the keyboard no longer pops up after disabling the multi-finger keyboard gesture; external-display mouse capture restored; fixed right-stick drift after turning off motion assist or leaving the in-stream menu; stale controller input is cleared on focus loss / disconnect and trigger pressure merges correctly; avoid input stalls from controller battery polling
- **UI**: settings keyword search; redesigned controller visualization diagnostics; crown market uses a side navigation bar and compact cards in landscape and is no longer covered by system bars; the app list focuses the running or first app
- **Performance & audio**: host pacing uses the native timeline with better 60 Hz frame pacing; EasyTier reuses in-progress direct-connection probes and updates its shared core to r8; fixed the API 22 PCM passthrough crash and AC-3 / E-AC-3 passthrough fallback to Opus
- **Other**: fixed keys collapsing into a vertical column after re-entering a stream and zero resolution scale edge cases; CI dependency cache governance; unused string and invalid translation cleanup

**12.19.2**

- **Theme**: dialogs, settings, pressed states and on-accent text follow the theme accent and text colours instead of a hard-coded brand pink
- **Crown**: the back key in smart hide's "select on screen" panel returns to the key list and restores the previous binding; that panel's confirm button follows the theme colour; leaving a key config page now releases the key highlight
- **Input**: mouse lock detection no longer waits a fixed 350 ms and uses evidence-based confirmation instead; the selection dashed border uses a fixed state colour
- **Details**: "local image" background source opens the picker directly; back key on the edit layout page returns to the crown submenu; fixed the edit-page smart-hide crash and the white-on-white text

Full history: [Releases](https://github.com/MoonofBridge24/moonlight-vplus/releases).

## Getting Started

### Requirements

- Android 5.0+ (API 22)
- Device with HEVC / AV1 hardware decoding (recommended)
- 5 GHz / 6 GHz Wi-Fi or wired LAN connection
- A host PC running [Foundation Sunshine](https://github.com/AlkaidLab/foundation-sunshine) (recommended). Standard streaming also works with [Sunshine](https://github.com/LizardByte/Sunshine); legacy NVIDIA GameStream may work on existing setups.

### Installation

Download the latest APK from [Releases](https://github.com/MoonofBridge24/moonlight-vplus/releases/latest), install it, and pair it with your host.

Optionally, [add the app to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MoonofBridge24/moonlight-vplus) to install it and track updates; the app's built-in update prompt stays on, so you may see both.

For the first stream, start with a conservative profile:

- 1080p, 60 FPS
- H.264 or Auto codec
- HDR off
- 10-20 Mbps bitrate
- Host PC connected by Ethernet when possible

After that is stable, raise resolution, frame rate, bitrate, HEVC / AV1, HDR, and V+ enhanced options one at a time.

### Host Choice

- **Foundation Sunshine (recommended)**: the companion host for Moonlight V+, providing standard streaming and supported V+ extensions such as microphone forwarding and host display control. Feature availability depends on the host version.
- **Sunshine**: supports standard Moonlight streaming; some V+ extensions need Foundation Sunshine.
- **GeForce Experience / NVIDIA GameStream**: a legacy compatibility path for existing setups. Choose Foundation Sunshine for a new installation.

### If Something Goes Wrong

- Black screen or decoder crash: try H.264, turn HDR off, lower resolution / FPS, then reconnect.
- Stutter or "slow connection": lower bitrate first, then check Wi-Fi quality, packet loss, and latency variance in the performance overlay.
- Android TV / TV box issues: test 1080p60 H.264 before trying HEVC, AV1, HDR, or high refresh rates.
- Internet streaming issues: verify local LAN streaming works before configuring port forwarding, UPnP, EasyTier, Tailscale, or other VPN paths.

Useful references:

- [Moonlight V+ Q&A](FAQ_EN.md)
- [Moonlight setup guide](https://github.com/moonlight-stream/moonlight-docs/wiki/Setup-Guide)
- [Moonlight troubleshooting guide](https://github.com/moonlight-stream/moonlight-docs/wiki/Troubleshooting)
- [V+ feature guide](docs/USER_GUIDE_EN.md)
- [First connection with Foundation Sunshine](docs/GETTING_STARTED_EN.md)
- [Foundation Sunshine compatibility matrix](docs/COMPATIBILITY_EN.md)
- [Backups and migration](docs/BACKUP_AND_MIGRATION_EN.md)

### Building from Source

Install JDK 17, Android SDK 36, Build Tools 36.0.0, NDK 28.2.13676358, and CMake 3.22.1 first. The build also needs two Git submodules and a separate [audio-haptics SDK](https://github.com/AlkaidLab/moonlight-audio-haptics) checkout; see [CI](.github/workflows/android-ci.yml) for the pinned revision.

```bash
git clone --recurse-submodules https://github.com/MoonofBridge24/moonlight-vplus.git
cd moonlight-vplus
git clone https://github.com/AlkaidLab/moonlight-audio-haptics.git ../moonlight-audio-haptics
git -C ../moonlight-audio-haptics checkout b3f97c3bb7500ea7b1985aea568e5c7b40308d3b
./gradlew :app:assembleNonRootDebug -PaudioHapticsSdkDir="$PWD/../moonlight-audio-haptics"
```

On Windows PowerShell, use `.\gradlew.bat :app:assembleNonRootDebug -PaudioHapticsSdkDir="$PWD/../moonlight-audio-haptics"` for the last line. Release distribution also requires signing. A local build can omit `app/google-services.json`, but Firebase reporting will not work without it.

## Foundation Sunshine Enhanced Features

The following features require **[Foundation Sunshine](https://github.com/AlkaidLab/foundation-sunshine)** on the host side:

| Feature | Description | Host requirement |
|---------|-------------|-------------|
| Mic redirect | Microphone audio forwarding to the host | Foundation Sunshine 2025.0720+ |
| Live bitrate adjustment | Dynamically tune video bitrate during a session | — |
| Super menu commands | Send advanced control commands to the host from the in-stream menu | — |
| App desktop polish | Sync host app icons; custom sorting and grouping | — |
| Host auto-optimization | Auto-negotiate resolution/DPI, touch keyboard, and state memory | — |

Features without a listed minimum still need release-build verification. See the [compatibility matrix](docs/COMPATIBILITY_EN.md) for version evidence and how to update it.

## Contributing

Issues and Pull Requests are welcome!

Before reporting a problem, check the [Q&A](FAQ_EN.md). See the [privacy notice](PRIVACY_POLICY_EN.md) for analytics and crash-report handling.

### Contributors

| Contributor | Focus Area |
|-------------|------------|
| [@cjcxj](https://github.com/cjcxj) | Custom keys, touch menu, accessibility |
| [@alonsojr1980](https://github.com/alonsojr1980) | SoC decoder optimization |
| [@Xmqor](https://github.com/Xmqor) | Gamepad aiming |
| [@TrueZhuangJia](https://github.com/TrueZhuangJia) | Enhanced multi-touch |
| [@WACrown](https://github.com/WACrown) | Custom key system |

## Acknowledgments

- [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) — upstream project
- [Sunshine](https://github.com/LizardByte/Sunshine) — open-source game streaming host

## License

This project is licensed under the [GPL v3](LICENSE.txt).

---

<div align="center">
  <sub>Find it useful? Give us a ⭐!</sub>
</div>
