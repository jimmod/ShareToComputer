# Privacy Policy — Share to Computer

**Last updated:** December 29, 2026

**Share to Computer** (`com.jim.sharetocomputer`) is an open-source local file transfer app that works entirely on your local network (Wi-Fi, Hotspot, Ethernet, or VPN).

## Data Collection
- **We do not collect, store, transmit, or share any personal data.**
- The app contains **no analytics, no advertising SDKs, no tracking, and no cloud servers**.
- All files, photos, videos, and text you share or receive are transferred **directly between your devices** over your local network.

## Permissions Used
- **Internet / Network / Wi-Fi state**: Used solely to host a temporary HTTP server on your local network so your computer or another device can send and receive files directly.
- **Notifications (`POST_NOTIFICATIONS`)**: Used to show the active sharing server controls (with a Stop button) and notify you when files are received from a browser.
- **Foreground Service (`FOREGROUND_SERVICE_DATA_SYNC`)**: Keeps the local transfer server running reliably while you switch apps during a transfer.
- **Camera** (via ZXing QR scanner, only when tapping Scan QR): Used solely to scan a sharing URL QR code from another device. No photos or video are stored or transmitted.
- **Files & Media**: Selected exclusively via Android's system Photo Picker and Document Picker; the app only accesses items you explicitly choose.

## Diagnostic Logs
- Diagnostic logs (`mylog.log`) are stored locally inside the app's private storage and are never sent anywhere unless you explicitly tap **Download log**.

## Contact
If you have any questions about this privacy policy, please open an issue at:
https://github.com/jimmod/ShareToComputer/issues
