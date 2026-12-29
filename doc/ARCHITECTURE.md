# ShareToComputer — Architecture

## 1. High-Level Overview

ShareToComputer is a single-module Android application (`:app`) written in Kotlin using an **MVVM** presentation layer, **Koin** for dependency injection, **AndroidX Navigation + ViewPager** for UI structure, **Foreground Services** for background transfer lifecycles, and **NanoHTTPD** for embedded HTTP servers.

```mermaid
flowchart TD
    subgraph UI["UI Layer (Activities & Fragments)"]
        MA[MainActivity]
        MF[MainFragment + ViewPager]
        SF[SendFragment]
        RF[ReceiveFragment]
        STF[SettingFragment]
        AF[AboutFragment]
        AA[ActionActivity]
    end

    subgraph VM["ViewModels & Navigation"]
        MVM[MainViewModel]
        SVM[SendViewModel]
        RVM[ReceiveViewModel]
        RN[ReceiveNavigation]
        SN[SettingNavigation]
    end

    subgraph Services["Foreground Services"]
        WSS[WebServerService]
        WUS[WebUploadService]
        DS[DownloadService]
    end

    subgraph Web["Embedded HTTP Servers (NanoHTTPD)"]
        WS[WebServer]
        WST[WebServerText]
        WSSingle[WebServerSingleFile]
        WSMulti[WebServerMultipleFiles]
        WSR[WebServerReceive]
    end

    subgraph Gateways["System Gateways & Utilities"]
        AH[ActivityHelper / ActivityResultRegistry]
        WA[WifiApi]
        EXT[ContextExt]
        LOG[MyLog / XLog]
    end

    MA --> MF
    MF --> SF
    MF --> RF
    MF --> STF
    STF --> SN --> AF

    MF --> MVM
    SF --> SVM
    RF --> RVM
    RVM --> RN

    MVM --> WSS
    SVM --> AH
    SVM --> WA
    SVM --> WSS
    RN --> AH
    RVM --> DS
    RN --> WUS
    AA --> WSS
    AA --> DS

    WSS --> WST
    WSS --> WSSingle
    WSS --> WSMulti
    WUS --> WSR
    WST --> WS
    WSSingle --> WS
    WSMulti --> WS
    WSR --> WS
```

---

## 2. Package Structure

All source code lives under `app/src/main/java/com/jim/sharetocomputer/`:

| Package / File | Responsibility |
|---|---|
| `Application.kt` | Initializes uncaught exception handler, XLog file/Logcat logging, and Koin DI (`applicationModule`). |
| `Modules.kt` | Koin DI definitions for ViewModels, WebServer factories, Navigation helpers, `WifiApi`, and `ActivityHelper`. |
| `ShareRequest.kt`, `ShareInfo.kt`, `QrCodeInfo.kt`, `Message.kt` | Domain models (`Parcelable` requests, Gson JSON DTOs for `/info` and QR payloads, error constants). |
| `WebServerService.kt` | Foreground service managing send-mode `WebServer` instances, port allocation (`8080..8100`), Wi-Fi disconnect listener, and `StopperThread` (5-min idle auto-stop). |
| `WebUploadService.kt` | Foreground service managing receive-mode `WebServerReceive`, port allocation, and Wi-Fi disconnect listener. |
| `DownloadService.kt` | Foreground service fetching `/info` from a sender and enqueueing downloads via Android `DownloadManager`. |
| `ActionActivity.kt` | Translucent/headless activity triggered by notification actions (`STOP_SHARE`, `STOP_DOWNLOAD`) to stop running services. |
| `webserver/` | `NanoHTTPD` server hierarchy (`WebServer`, `WebServerText`, `WebServerSingleFile`, `WebServerMultipleFiles`, `WebServerReceive`) and `InputStreamNotifyWebServer`. |
| `ui/main/` | `MainActivity`, `MainFragment`, `MainViewModel`, `SectionsPagerAdapter`. |
| `ui/send/` | `SendFragment`, `SendViewModel`. |
| `ui/receive/` | `ReceiveFragment`, `ReceiveViewModel`, `ReceiveNavigation`. |
| `ui/setting/` | `SettingFragment`, `SettingNavigation`, `AboutFragment`. |
| `gateway/` | `ActivityHelper` (bridges `ActivityResultRegistry` / ZXing scan into suspending coroutines), `WifiApi`. |
| `coroutines/` | `TestableDispatchers` abstraction over `Dispatchers.Main/Default/IO/Unconfined` for deterministic unit tests. |
| `ext/` | `ContextExt.kt` extension functions (`getIp`, `isOnWifi`, `getFileName`, `getAppVersionName`, `getAppVersionCode`, `convertDpToPx`). |
| `logging/` | `MyLog` (XLog wrapper writing to Logcat + `filesDir/log/mylog.log`), `KoinLogger`, `MyUncaughtExceptionHandler`. |

---

## 3. Key Architectural Patterns

### 3.1 UI, Navigation & DataBinding
- **Single-Activity Navigation**: `MainActivity` hosts a `NavHostFragment` configured with `res/navigation/nav_main.xml` (`fragment_main` → `fragment_about`).
- **Tab Layout**: `MainFragment` contains a `ViewPager` + `TabLayout` driven by `SectionsPagerAdapter` with three tabs: `SendFragment`, `ReceiveFragment`, and `SettingFragment`.
- **DataBinding + LiveData**: `fragment_send.xml` and `fragment_receive.xml` bind directly to `SendViewModel` and `ReceiveViewModel` (`LiveData` / `MediatorLiveData`) for reactive visibility, URL display, QR code drawable, and button enablement.

### 3.2 Shared Service State & Mutual Exclusion
- `WebServerService` and `WebUploadService` expose static `MutableLiveData` properties (`isRunning`, `port`) on their companion objects.
- `SendViewModel.isAbleToShare()` observes `WebUploadService.isRunning` via a `MediatorLiveData` to disable sending while receiving from computer is active.
- `ReceiveViewModel.isAbleToReceive()` observes `WebServerService.isRunning` via a `MediatorLiveData` to disable receiving while sending is active.

### 3.3 Embedded HTTP Server Design
- All servers extend `WebServer(port) : NanoHTTPD(port)`.
- `WebServer` tracks `lastAccessTime` and provides `infoResponse(total, files)` for the `/info` JSON endpoint.
- `InputStreamNotifyWebServer` wraps response `InputStream`s so that long-running file or ZIP transfers continually refresh `lastAccessTime`, preventing `StopperThread` from terminating active downloads.
- `WebServerMultipleFiles` streams ZIP archives on the fly using `PipedOutputStream` / `PipedInputStream` fed by a background coroutine writing into `ZipOutputStream` with `Deflater.NO_COMPRESSION` (fast streaming without temp files on disk).

### 3.4 Data Flow Sequences

#### Send Flow (Share Intent or In-App Picker)
```mermaid
sequenceDiagram
    participant User
    participant MainActivity / SendViewModel
    participant WebServerService
    participant WebServer
    participant Browser / Receiver

    User->>MainActivity / SendViewModel: Share content / pick files
    MainActivity / SendViewModel->>WebServerService: startForegroundService(ShareRequest)
    WebServerService->>WebServerService: findFreePort(8080..8100)
    WebServerService->>WebServer: start() + start StopperThread
    WebServerService-->>MainActivity / SendViewModel: LiveData(isRunning=true, port)
    Browser / Receiver->>WebServer: GET / or /info or /zip or /<index>
    WebServer-->>Browser / Receiver: Stream content (updates lastAccessTime)
    Note over WebServerService: Stops on user action, Wi-Fi drop, or 5m idle
```

#### Receive via Computer Flow
```mermaid
sequenceDiagram
    participant User
    participant ReceiveViewModel
    participant WebUploadService
    participant WebServerReceive
    participant Browser

    User->>ReceiveViewModel: Tap "From computer"
    ReceiveViewModel->>WebUploadService: startForegroundService()
    WebUploadService->>WebServerReceive: start() on free port
    Browser->>WebServerReceive: GET /
    WebServerReceive-->>Browser: receive.html upload form
    Browser->>WebServerReceive: POST /upload (multipart/form-data)
    WebServerReceive->>WebServerReceive: Save to Downloads/ & post notification
    WebServerReceive-->>Browser: upload_success.html (or upload_failed_file_exist.html)
```

---

## 4. Dependency Injection (Koin)
`Modules.kt` defines `applicationModule`:
- `factory`: `WebServerText`, `WebServerSingleFile`, `WebServerMultipleFiles`, `SettingNavigation`, `WifiApi`, `ActivityHelper`
- `viewModel`: `MainViewModel`, `SendViewModel`, `ReceiveViewModel`

Classes marked with `@AllOpen` are opened at compile time via the Kotlin `allopen` plugin so Mockito can mock them in unit tests.

---

## 5. Testing Strategy
- **Unit Tests (`app/src/test`)**: JUnit 4 + Robolectric + Mockito / Mockito-Kotlin + Koin Test + Espresso Intents. Covers `MainActivity`, `ActionActivity`, `WebServerService`, `StopperThread`, all `WebServer*` classes, ViewModels, Navigation helpers, `WifiApi`, `ActivityHelper`, and `ContextExt`.
- **Instrumentation Tests (`app/src/androidTest`)**: Espresso UI tests for `SendFragment`, `ReceiveFragment`, `SettingFragment`, `DownloadService`, and Fastlane Screengrab screenshot automation.
- **Shared Test Code (`app/src/sharedTest`)**: Common helpers (`Helper.kt`) and `DirectDispatcher.kt` for synchronous coroutine execution in tests.
- **Code Coverage**: JaCoCo (`jacocoTestReport` task).

---

## 6. Build & Toolchain
- **Build System**: Gradle `8.11.1`, Android Gradle Plugin `8.9.1`, Kotlin `2.0.21`, JVM Target `17`.
- **Android SDK**: `minSdk 23`, `compileSdk 36`, `targetSdk 36`.
- **Core Libraries**: AndroidX (`appcompat`, `core-ktx`, `constraintlayout`, `navigation`, `preference-ktx`), Material Components, Kotlin Coroutines `1.10.2`, Koin `4.0.0`, NanoHTTPD `2.3.1`, Gson `2.13.1`, ZXing Android Embedded `4.3.0`, XLog `1.11.0`.
