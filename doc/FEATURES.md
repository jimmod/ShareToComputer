# ShareToComputer — Features

**ShareToComputer** is an Android application that enables fast, local Wi-Fi file and text transfer between an Android device and a computer or another Android device—without installing any software on the computer.

---

## 1. Send (Phone → Computer / Other Phone)

Users can share content from their phone by starting an embedded HTTP server on the local Wi-Fi network.

### 1.1 Entry Points
- **Android System Share Sheet**:
  - `Intent.ACTION_SEND` with `text/*` MIME type → shares plain text.
  - `Intent.ACTION_SEND` with any other MIME type (`*/*`) → shares a single file via `EXTRA_STREAM`.
  - `Intent.ACTION_SEND_MULTIPLE` (`*/*`) → shares multiple files via `EXTRA_STREAM`.
- **In-App Send Tab**:
  - **Share File**: Opens the system document picker (`ACTION_OPEN_DOCUMENT`, multi-select enabled).
  - **Share Image/Video**: Opens the media picker (`ACTION_PICK`, multi-select enabled).

### 1.2 Serving Behavior
- Requires an active Wi-Fi connection; otherwise displays an error toast (`Connection to Wi-Fi network is required`).
- Disabled while **Receive from Computer** (`WebUploadService`) is active to avoid port/session conflicts.
- Starts `WebServerService` as a foreground service on the first available port in `8080..8100`.
- Displays:
  - A browser-accessible URL: `http://<device-ip>:<port>`.
  - A 200dp × 200dp QR code encoding JSON metadata (`QrCodeInfo`) for phone-to-phone receiving.
  - A **Stop sharing** button in both the app UI and the persistent foreground notification.

### 1.3 Content Modes & HTTP Endpoints

| Mode | Server Class | Endpoints | Behavior |
|---|---|---|---|
| **Text** | `WebServerText` | `GET /info`<br>`GET /*` | Returns `ShareInfo` JSON with `<timestamp>.txt`.<br>Returns plain text (`text/plain`) with `Content-Disposition: filename="<timestamp>.txt"`. |
| **Single File** | `WebServerSingleFile` | `GET /info`<br>`GET /*` | Returns `ShareInfo` JSON with the resolved display filename.<br>Streams the `ContentResolver` `InputStream` with `Content-Disposition: filename="<name>"`. |
| **Multiple Files** | `WebServerMultipleFiles` | `GET /`<br>`GET /<index>`<br>`GET /zip`<br>`GET /info` | Renders an HTML file listing page (`assets/web/main.html`) with individual download links and a **Download all as zip** button.<br>Streams the file at `<index>`.<br>Streams an uncompressed (`Deflater.NO_COMPRESSION`) ZIP archive of all shared files on the fly.<br>Returns `ShareInfo` JSON listing all files. |

### 1.4 Auto-Stop & Lifecycle Safeguards
- **Inactivity Timeout**: `StopperThread` monitors `WebServer.lastAccessTime` (updated on every HTTP request and every stream read via `InputStreamNotifyWebServer`) and automatically stops `WebServerService` after **5 minutes** of inactivity.
- **Wi-Fi Disconnect**: Automatically stops `WebServerService` if the Wi-Fi connection drops.

---

## 2. Receive (Computer / Other Phone → Phone)

The **Receive** tab supports receiving files from either another Android device running ShareToComputer or from any computer web browser.

### 2.1 Receive from Another Phone (QR Code)
- Tapping **Scan QR code** launches the ZXing barcode scanner.
- Parses the scanned JSON payload (`QrCodeInfo`):
  ```json
  {
    "version": 2,
    "url": "http://192.168.0.100:8080"
  }
  ```
- If `version > QR_CODE_VERSION`, warns the user that a newer QR code version was detected.
- If JSON parsing fails, shows an `Unknown QR code format` toast.
- Starts `DownloadService` (foreground service), which:
  1. Fetches `GET <url>/info` and parses `ShareInfo` (`total`, `files[].filename`).
  2. Enqueues each file (`<url>/<index>`) into Android's `DownloadManager`, saving into the public `Downloads/` directory.
  3. Tracks completion via `DownloadManager.ACTION_DOWNLOAD_COMPLETE`, updates notification progress (`Download X of Y files`), shows a completion toast, and stops itself when all files finish.
  4. Provides a **Stop** action on the foreground notification.

### 2.2 Receive from Computer (Web Upload)
- Disabled while **Send** (`WebServerService`) is active.
- Tapping **From computer** starts `WebUploadService` (foreground service) hosting `WebServerReceive` on the first free port in `8080..8100`.
- Displays `http://<device-ip>:<port>` and a **Stop receiving** button.
- **HTTP Endpoints**:
  - `GET /`: Serves the upload form (`assets/web/receive.html`).
  - `POST /upload`: Accepts `multipart/form-data` with field `fileToUpload`:
    - Rejects non-POST requests with `405 Method Not Allowed`.
    - Rejects missing file with `400 Bad Request`.
    - If a file with the same name already exists in `Downloads/`, returns `400 Bad Request` with `assets/web/upload_failed_file_exist.html`.
    - Otherwise writes the uploaded file to `Downloads/`, posts a tap-to-open notification (using `FileProvider` URI + `Intent.ACTION_VIEW`), and returns `200 OK` with `assets/web/upload_success.html`.
- Automatically stops if Wi-Fi disconnects.

---

## 3. Settings & Diagnostics

The **Setting** tab (`SettingFragment` / `PreferenceFragmentCompat`) provides:
- **Download log**: Copies the internal XLog log file (`filesDir/log/mylog.log`) to the public `Downloads/` directory.
- **Send Feedback**: Opens an email client (`ACTION_SEND`, `message/rfc822`) pre-populated with `sharetocomputer@gmail.com`, device metadata (app version, brand/model/board/device, Wi-Fi status & IP), and the attached `mylog.log` via `FileProvider`.
- **About**: Navigates to `AboutFragment` displaying the app logo, version name, GitHub source code URL, and GPLv3 license notice.

---

## 4. Localization
- English (default): `app/src/main/res/values/strings.xml`
- Polish: `app/src/main/res/values-pl/strings.xml`
- Russian: `app/src/main/res/values-ru/strings.xml`
