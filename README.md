![GitHub](https://img.shields.io/github/license/jimmod/ShareToComputer.svg)
[![Android CI](https://github.com/jimmod/ShareToComputer/actions/workflows/ci.yml/badge.svg)](https://github.com/jimmod/ShareToComputer/actions/workflows/ci.yml)
[![GitHub release](https://img.shields.io/github/release/jimmod/ShareToComputer.svg)](https://github.com/jimmod/ShareToComputer/releases/latest)

# Share to Computer

Share files, images, videos, and text/links between your phone and your computer (or other phones) over local Wi-Fi — **no installation required on your computer**.

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png"
     alt="Get it on F-Droid"
     height="80">](https://f-droid.org/packages/com.jim.sharetocomputer/)
[<img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png"
     alt="Get it on Google Play"
     height="80">](https://play.google.com/store/apps/details?id=com.jim.sharetocomputer)
[<img src="https://i.ibb.co/q0mdc4Z/get-it-on-github.png"
     alt="Get it on Github"
     height="80">](https://github.com/jimmod/ShareToComputer/releases/latest)

## Features
- **Unified Sharing Hub**: Tap **Start Sharing** once to both send and receive in the same session.
- **Add/Remove on the Fly**: Tap **`+`** next to **Shared Items** to add images/videos, files, or text/links—the browser auto-syncs automatically.
- **Send from Computer to Phone**: Expand **Send to Phone** in the browser to drag-and-drop multiple files directly into your phone's `Downloads` folder (with live progress bar, auto-rename for duplicates, and per-file notifications).
- **Phone-to-Phone QR Transfer**: Share a plain URL QR code that works with both Share to Computer and any standard QR scanner.
- **Modern UI & Dark Mode**: Jetpack Compose + Material 3 on Android (edge-to-edge, Android 10+) and a matching offline-ready browser UI with light/dark theme.
- **Private & Local**: No ads, no analytics, no cloud—transfers stay on your local network (Wi-Fi, Hotspot/Tethering, Ethernet, or VPN).

## Screenshots

| Ready | Sharing Live | Settings | About |
| :---: | :---: | :---: | :---: |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01_hub_ready.png" width="200" alt="Ready" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02_hub_sharing.png" width="200" alt="Sharing Live" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03_settings.png" width="200" alt="Settings" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04_about.png" width="200" alt="About" /> |

## How to use
1. Open **Share to Computer** and tap **Start Sharing** (or share directly from another app via Android's Share sheet).
2. Add files, images/videos, or text/links using the **`+`** button.
3. Open the displayed URL (e.g. `http://192.168.0.100:8080`) in your computer's browser, or scan the QR code from another phone.
4. Download individual items, download all as a `.zip`, or expand **Send to Phone** to upload files from your computer to your phone.

## Documentation
- [Features](doc/FEATURES.md)
- [Architecture](doc/ARCHITECTURE.md)
- [Privacy Policy](doc/PRIVACY_POLICY.md)
