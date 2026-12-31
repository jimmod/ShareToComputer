# ShareToComputer — Features

**Share to Computer** is an open-source Android app (GPLv3) that enables fast, private local file, photo, and text transfers between an Android device and any computer or another Android device over Wi-Fi, hotspot, or VPN — with no cloud servers, no ads, and no software to install on the computer.

---

## 1. Unified Sharing Hub

Instead of separate Send and Receive screens, Share to Computer provides a single unified hub where you can manage shared items and start/stop one local HTTP server.

### 1.1 Adding Content to Share
- **Android System Share Sheet**:
  - `Intent.ACTION_SEND` with `text/*` MIME type → adds a text/link item and starts the server (if on Wi-Fi/hotspot/VPN).
  - `Intent.ACTION_SEND` with any other MIME type (`*/*`) → adds a single file item and starts the server.
  - `Intent.ACTION_SEND_MULTIPLE` (`*/*`) → adds multiple file items and starts the server.
- **In-App `+` Menu** (next to **Shared Items**):
  - **Image / Video**: Uses the Android Photo Picker (`ACTION_PICK_IMAGES` on API 33+, filtered `ACTION_OPEN_DOCUMENT` on older versions).
  - **File**: Opens the system document picker (`ACTION_OPEN_DOCUMENT`, multi-select enabled).
  - **Text / Link**: Opens an in-app dialog to share plain text or URLs.

### 1.2 Managing Shared Items
- **Tap to Open**:
  - File items open via `Intent.ACTION_VIEW` with `FLAG_GRANT_READ_URI_PERMISSION` (shows a snackbar if no app can handle that MIME type).
  - Text items open `http://` / `https://` URLs in the browser, or copy plain text to the clipboard.
- **Uploaded Badge**: Items added from a connected browser/device display a subtle **Uploaded** pill badge.
- **Remove / Clear**: Remove individual items or clear the entire list at any time; connected browsers sync automatically.

### 1.3 Live Server Card
- Shows connection status (`Wi-Fi • Ready`), **Start Sharing / Stop Sharing** button, server URL (`http://<ip>:<port>`, tap to copy), and **Show QR Code** dialog (encodes the plain URL without any passcode).
- Displays a dismissible banner if a configured custom port is busy and the server automatically fell back to another port.
- Persistent foreground service notification displays the live URL and a **Stop** action.

---

## 2. Group Share & Room Passcode

Compact toggles beneath **Start Sharing / Stop Sharing** (persisted via `AppPreferences`):

- **Share uploads (Group Mode)**: When enabled, files uploaded from any browser/device are saved to `Downloads/` **and** automatically added to `SharedItemsRepository` (`fromUpload = true`), so every connected device immediately sees and can download them.
- **Passcode**: Optional room lock for shared/public Wi-Fi.
  - Opens a dialog pre-filled with a random 4-digit PIN (regenerate, edit, enable, update, or disable).
  - Protects `/api/items`, `/api/zip`, `/item/{id}`, `/api/upload`, `/api/text`, `/info`, and `/{index}` behind a constant-time check (`POST /api/auth`) that issues an `HttpOnly; SameSite=Strict` random session cookie (`stc_session`).
  - Browser displays a matching Soft Indigo/Lavender passcode gate on load and immediately re-locks on any `401`.
  - QR codes never embed the passcode in the URL.

---

## 3. Browser Web UI (Offline Self-Contained)

Served from `app/src/main/assets/web/index.html` with zero external CDN dependencies and a matching Soft Indigo/Lavender light/dark theme:

- **Auto-Sync**: Periodically polls `GET /api/items` so items added/removed on the phone (or uploaded by others) appear automatically.
- **Open Inline or Download**:
  - Clicking an item opens `/item/{id}?inline=1` (`Content-Disposition: inline`) in a new browser tab so images, PDFs, media, and text preview directly.
  - Explicit **Download** button downloads via `/item/{id}` (`Content-Disposition: attachment`).
  - **Copy** button for text items and **Download All (.zip)** via `GET /api/zip`.
- **Collapsible "Send to Phone" Section** (default collapsed):
  - Drag-and-drop or browse to upload files (`POST /api/upload`) with a live progress bar.
  - Duplicate filenames are automatically renamed (`name (1).ext`, etc.) instead of failing.
  - Compact **Send Text or Link** form (`POST /api/text`) posts text/links straight into the shared hub.
  - Every received file triggers a tap-to-open notification on the phone.

---

## 4. Phone-to-Phone Receiving (QR Code)

- Tapping the **Scan QR code** icon in the top bar launches the ZXing scanner.
- Accepts plain URLs (`http://...` / `https://...`) as well as legacy JSON `QrCodeInfo` payloads (`{"version": 2, "url": "..."}`).
- Starts `DownloadService`, which fetches `GET <url>/info`, enqueues files into Android's `DownloadManager` (`Downloads/`), tracks progress in a foreground notification with a **Stop** action, and stops automatically when finished.

---

## 5. Settings & About

Accessed via the gear icon in the top bar:
- **Server Port**: Choose **Automatic** (default, tries `8080–8100` then ephemeral port `0`) or a custom port (`1024–65535`) with automatic fallback if busy.
- **Download log**: Copies `filesDir/log/mylog.log` to `Downloads/`.
- **Send feedback on GitHub**: Opens `https://github.com/jimmod/ShareToComputer/issues/new`.
- **About**: Shows app icon, version (`3.0.0`), GitHub repository link, and GPLv3 license notice.

---

## 6. Build Variants & Localization
- **Debug variant**: Installs side-by-side as `com.jim.sharetocomputer.debug` (`Share to Computer (D)`) with a yellow launcher icon and dynamic `FileProvider` authority (`${applicationId}.provider`).
- **Localization**:
  - English (default): `app/src/main/res/values/strings.xml`
  - Dutch: `app/src/main/res/values-nl/strings.xml`
  - Polish: `app/src/main/res/values-pl/strings.xml`
  - Portuguese (Brazil): `app/src/main/res/values-pt-rBR/strings.xml`
  - Russian: `app/src/main/res/values-ru/strings.xml`
