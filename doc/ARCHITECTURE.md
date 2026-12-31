# ShareToComputer — Architecture

## 1. High-Level Overview

ShareToComputer is a single-module Android application (`:app`) written in Kotlin using **Jetpack Compose + Material 3**, **Navigation Compose**, **Koin** dependency injection, **Kotlin Coroutines + `StateFlow`**, **Foreground Services**, and **NanoHTTPD** for the unified embedded HTTP server.

```mermaid
flowchart TD
    subgraph UI["UI Layer (Jetpack Compose)"]
        MA[MainActivity / NavHost]
        HS[HubScreen]
        SS[SettingsScreen]
        AS[AboutScreen]
        AA[ActionActivity]
    end

    subgraph State["State & Preferences"]
        HVM[HubViewModel]
        REPO[SharedItemsRepository]
        PREFS[AppPreferences]
    end

    subgraph Services["Foreground Services"]
        SSS[ShareServerService]
        DS[DownloadService]
    end

    subgraph Web["Embedded HTTP Server (NanoHTTPD)"]
        WS[WebServer]
        UWS[UnifiedWebServer]
        HTML["assets/web/index.html"]
    end

    subgraph Utils["Gateways & Utilities"]
        WA[WifiApi]
        EXT[ContextExt]
        LOG[MyLog / XLog]
    end

    MA --> HS
    MA --> SS
    MA --> AS
    HS --> HVM
    HVM --> REPO
    HVM --> PREFS
    HVM --> SSS
    SS --> PREFS
    HS --> DS
    AA --> SSS
    AA --> DS

    SSS --> PREFS
    SSS --> WA
    SSS --> UWS
    UWS --> WS
    UWS --> REPO
    UWS --> PREFS
    UWS --> HTML
    SSS --> EXT
    DS --> LOG
```

---

## 2. Package Structure

All source code lives under `app/src/main/java/com/jim/sharetocomputer/`:

| Package / File | Responsibility |
|---|---|
| `Application.kt` | Initializes `MyUncaughtExceptionHandler`, XLog logging, and Koin DI (`applicationModule`). |
| `Modules.kt` | Koin DI definitions: `SharedItemsRepository`, `AppPreferences`, `UnifiedWebServer` factory, and `WifiApi`. |
| `ShareInfo.kt`, `QrCodeInfo.kt` | Gson DTOs for legacy `/info` endpoint and QR code payloads. |
| `ShareServerService.kt` | Foreground service managing `UnifiedWebServer`, port selection (custom `1024..65535` or automatic `8080..8100` / ephemeral `0` with fallback message), persistent notification, and server lifecycle. |
| `DownloadService.kt` | Foreground service fetching `/info` from a sender and enqueueing downloads via Android `DownloadManager` using a lifecycle-scoped `CoroutineScope`. |
| `ActionActivity.kt` | Headless activity triggered by notification actions (`STOP_SHARE`, `STOP_DOWNLOAD`) to stop running services. |
| `data/AppPreferences.kt` | `SharedPreferences`-backed `StateFlow` store for `autoShareUploads`, `passcodeEnabled`, `passcode`, and `customPort`. |
| `data/ShareItem.kt` | Models for `ShareItem`, `ShareItemType`, `ShareItemDto`, and `ShareItemsResponse` (including `fromUpload`). |
| `data/SharedItemsRepository.kt` | Singleton `StateFlow` repository of currently shared files/text items, exposing `snapshotDto()` for the web API. |
| `ui/main/MainActivity.kt` | Edge-to-edge `ComponentActivity` hosting Compose `NavHost` (`hub` → `settings` → `about`) and handling incoming `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intents. |
| `ui/hub/HubViewModel.kt` | Exposes reactive hub state (`items`, `isRunning`, `port`, `autoShareUploads`, `passcodeEnabled`, `passcode`, `customPort`, `portFallbackMessage`). |
| `ui/hub/HubScreen.kt` | Main sharing hub UI, `+` popup menu, `Share uploads` & `Passcode` pill toggles, `RoomPasscodeDialog`, QR code display/scanner, and tappable item list with `Uploaded` badges. |
| `ui/hub/SettingsScreen.kt` | Settings screen with `ServerPortDialog`, log export via `FileProvider`, GitHub issue feedback link, and About navigation. |
| `ui/hub/AboutScreen.kt` | App icon, version name, GitHub link, and GPLv3 license notice. |
| `ui/theme/Theme.kt` | Material 3 Soft Indigo/Lavender light & dark color schemes and typography. |
| `webserver/WebServer.kt` | Base `NanoHTTPD` wrapper with `lastAccessTime` tracking and `infoResponse()` helper. |
| `webserver/UnifiedWebServer.kt` | Single HTTP server handling UI assets, passcode session cookie auth, item listing/preview/download/ZIP streaming, file uploads to `MediaStore.Downloads`, and text/link posting. |
| `webserver/InputStreamNotifyWebServer.kt` | Stream wrapper that refreshes `lastAccessTime` while reading response bytes. |
| `gateway/WifiApi.kt` | Network interface / IP discovery helper (Wi-Fi, hotspot/tethering, Ethernet, VPN). |
| `coroutines/TestableDispatchers.kt` | Dispatcher abstraction (`Main`, `Default`, `IO`, `Unconfined`) for deterministic unit tests. |
| `ext/ContextExt.kt` | Context helpers (`isOnWifi`, `getIp`, `getFileName`, `getAppName`, `getAppVersionName`, etc.). |
| `logging/` | `MyLog` (XLog wrapper writing to Logcat + `filesDir/log/mylog.log`), `KoinLogger`, and `MyUncaughtExceptionHandler`. |

---

## 3. Unified HTTP API (`UnifiedWebServer`)

| Method & Path | Auth | Description |
|---|---|---|
| `GET /`, `GET /index.html` | Public | Serves the self-contained SPA (`assets/web/index.html`). |
| `GET /favicon.ico`, `GET /logo.png` | Public | Serves app icon assets. |
| `GET /api/auth/status` | Public | Returns `{"required": Boolean, "authenticated": Boolean}`. |
| `POST /api/auth` | Public | Validates `{"code":"..."}` using constant-time `MessageDigest.isEqual`; sets `HttpOnly; SameSite=Strict` `stc_session` cookie. |
| `GET /api/items` | Protected | Returns `ShareItemsResponse` JSON (`version`, `items[]` with `fromUpload`). |
| `GET /item/{id}` | Protected | Downloads item with `Content-Disposition: attachment` (or `inline` when `?inline=1`). |
| `GET /api/zip` | Protected | Streams all shared items as an uncompressed ZIP (`Deflater.NO_COMPRESSION`). |
| `POST /api/upload` | Protected | Saves `multipart/form-data` files to `MediaStore.Downloads` (auto-renaming duplicates), posts per-file notifications, and auto-adds to `SharedItemsRepository` if `autoShareUploads` is enabled. |
| `POST /api/text` | Protected | Accepts `{"text":"..."}` (max 64 KB) and adds it to `SharedItemsRepository` with `fromUpload = true`. |
| `GET /info`, `GET /{index}` | Protected | Legacy endpoints kept for compatibility with older QR receivers (`DownloadService`). |

---

## 4. Key Architectural Patterns

### 4.1 Auth & Keep-Alive Safety
- Session tokens are generated with `SecureRandom` and stored in memory (`ConcurrentHashMap.newKeySet`).
- Tokens are cleared immediately whenever the passcode changes or the server stops.
- Rejected unauthenticated `POST`/`PUT` requests include `Connection: close` so unread request bodies cannot corrupt HTTP/1.1 keep-alive connections.

### 4.2 Dynamic `FileProvider` Authority & Debug Variant
- `AndroidManifest.xml` defines `android:authorities="${applicationId}.provider"`, and `SettingsScreen.kt` resolves `"${context.packageName}.provider"`.
- The `debug` build type uses `applicationIdSuffix ".debug"` and `app/src/debug/res/` overrides (`Share to Computer (D)` + yellow icons) so debug and release APKs install side-by-side cleanly.

### 4.3 Dependency Injection (Koin)
`Modules.kt` defines `applicationModule`:
- `single`: `SharedItemsRepository`, `AppPreferences`
- `factory`: `UnifiedWebServer(context, repository, port, appPreferences)`, `WifiApi`

Classes annotated with `@AllOpen` are opened at compile time via `kotlin-allopen` for Mockito unit testing.

---

## 5. Testing Strategy
- **Unit Tests (`app/src/test`)**: JUnit 4 + Robolectric + Mockito / Mockito-Kotlin + Koin Test. Covers `MainActivity`, `ActionActivity`, `SharedItemsRepository`, `UnifiedWebServer` (including inline/attachment, passcode auth, and `POST /api/text`), `InputStreamNotifyWebServer`, `WifiApi`, and `ContextExt`.
- **Instrumentation Tests (`app/src/androidTest`)**: Compose UI screenshot test (`MainScreenTest` using `createAndroidComposeRule<MainActivity>()`) and `DownloadServiceTest`.
- **Shared Test Code (`app/src/sharedTest`)**: Common helpers and `DirectDispatcher.kt`.
- **CI & Lint**: `.github/workflows/ci.yml` runs `./gradlew lint testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease` with `warningsAsErrors true` (zero lint/compiler warnings).

---

## 6. Build & Toolchain
- **Build System**: Gradle `8.11.1`, Android Gradle Plugin `8.9.1`, Kotlin `2.0.21`, JVM Target `17`.
- **Android SDK**: `minSdk 29` (Android 10), `compileSdk 36`, `targetSdk 36`.
- **Release Shrinking**: R8 enabled (`minifyEnabled true`, `shrinkResources true`) with keep rules in `app/proguard-rules.pro` (~5.0 MB APK / ~5.8 MB AAB).
- **Core Libraries**: Jetpack Compose BOM `2025.04.01`, Material 3, Navigation Compose `2.9.0`, Koin `4.0.0`, Kotlin Coroutines `1.10.2`, NanoHTTPD `2.3.1`, Gson `2.13.1`, ZXing Android Embedded `4.3.0`, XLog `1.11.0`.
