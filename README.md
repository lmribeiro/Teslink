# Teslink

Teslink is an Android project that combines local Tesla browser projection, Android Auto Phone Mode and optional Bluetooth-triggered hotspot automation. This repository contains the public source for Teslink 1.4.4 (version code 29).

Download both APKs from the [Teslink 1.4.4 release](https://github.com/lmribeiro/Teslink/releases/tag/v1.4.4). Install **Teslink** and **Teslink Receiver** on the same arm64-v8a phone running Android 8.0 or later. Update both packages together. Android only accepts an in-place update when the signing certificate matches the installed app.

## Screenshots

The public interface shown in a clean demonstration with sample vehicle settings and an idle receiver state.

| Home | Vehicle & appearance |
| :---: | :---: |
| <img src="docs/images/home.png" alt="Teslink Home controls" width="270"> | <img src="docs/images/vehicle-appearance.png" alt="Model Y and exterior colour selection" width="270"> |
| **Settings** | **Trips** |
| <img src="docs/images/settings.png" alt="Redesigned Teslink settings" width="270"> | <img src="docs/images/trips.png" alt="Trips coming soon" width="270"> |

## Features

- **Mobile Hotspot** — direct internet sharing while locked on compatible Android builds, with optional automatic startup and shutdown on selected-car Bluetooth events.
- **Android Auto — Phone** — landscape Android Auto on the phone using the integrated Open Headunit receiver.
- **Android Auto — Tesla** — a separate headless receiver forwards Android Auto H.264 frames to a local browser, with browser control and optional browser audio.
- **Connection & preferences** — select your own paired Tesla and configure independent automation settings, disconnect delay, appearance and receiver preferences. Choose Model 3 or Model Y and a vehicle colour in the redesigned settings.
- **Trips** — Coming soon.

Direct hotspot control uses Android's **Modify system settings** special access. Android can still deny the request with error 14. Enable **Mobile Hotspot → Settings assistance fallback** and allow **Teslink · Drive assistance** to let Teslink use the hotspot switch while unlocked. This supports the qualified OPPO / ColorOS layout and the Portuguese Xiaomi layout. Other layouts may need [device-specific changes](DEVICE_COMPATIBILITY.md).

## Set up

1. Install both APKs from the same release or [build them from source](#build-from-source).
2. Select your own Tesla's classic phone/audio Bluetooth pairing in **Connection & preferences**. Grant Nearby Devices and notifications when prompted. Automatic actions are opt-in.
3. Configure Android Auto according to [Open Headunit's wireless/self-mode guidance](https://headunit.andrerinas.com/guides/wireless/). Recent Android Auto versions use their developer headunit server on `localhost:5277`.
4. For Tesla Mode, turn on your phone's internet-sharing hotspot, start projection and approve the local VPN route through **Set up Tesla browser address** if required.
5. While parked, connect the Tesla's Wi-Fi to the hotspot and open `http://169.254.77.1:8765/` in its browser. The address is a link-local endpoint defined by the project.

Opening the local address automatically starts or joins Android Auto projection. The first eligible browser on the active hotspot receives session access. **Switch browser** releases it. Bluetooth is the default audio route. Browser audio can be enabled in preferences before starting projection.

To prepare the server before you reach the car, open **Settings → Phone receiver → Android Auto setup**. Enable **Manage headunit server**, allow **Teslink · Drive assistance** in Android Accessibility, then enable **Start server on unlock**. This optional setting checks the local port after each unlock, even without Bluetooth. If the port is free, Teslink briefly opens Android Auto settings to start the server. It leaves the server running between trips. Turn the option off to restore session cleanup. The phone must be unlocked to start a stopped server.

For hotspot automation, enable Auto-connect and **Mobile Hotspot → Auto-start on Tesla Bluetooth** for the selected car. If Android supports direct control, enable **Allow hotspot while locked → Open permission**. Manual and pre-existing hotspots remain under your control.

On Portuguese Xiaomi phones where **PA Móvel** already works while locked, enable **Settings assistance fallback** and **Use Control centre while locked**. Keep the shortcut visible. Teslink can wake the screen briefly and tap it once when your Tesla connects. If Android requires authentication or the shortcut is unavailable, unlock to continue.

In **Bluetooth & Connection**, enable **Stop after disconnect**. Teslink waits for the configured **Disconnect delay** (60 seconds by default), then stops the hotspot it started, even with the screen locked. Reconnecting before the tap cancels shutdown.

To try this without the car, wait for the trip to end. With the hotspot off, tap **Test start while locked** and lock the phone within ten seconds. The test leaves the hotspot on under your control. When nobody needs the connection, tap **Test stop while locked** and lock the phone again. This explicit test disconnects all hotspot clients.

The optional Accessibility service has separate consent for hotspot and Android Auto headunit settings. It performs bounded Settings tasks, with manual fallback for unsupported layouts. Optional [force-stop recovery](DEVICE_COMPATIBILITY.md#optional-force-stop-recovery) is separately controlled and disabled by default. Configuration and the selected Bluetooth device are stored locally on the phone and set up by each user.

## Build from source

Requirements: Git, JDK 17, Android SDK platforms 34 and 36, build-tools 35.0.0, NDK 29.0.14206865 and CMake 3.22.1. Install the Android components using Android Studio's SDK Manager or the Android command-line tools. Set `JAVA_HOME` and `ANDROID_SDK_ROOT` (or `ANDROID_HOME`) to your own installation directories. The first build needs internet access to obtain dependencies.

On macOS or Linux:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./tools/Build-APKs.sh
```

On Windows (PowerShell):

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\tools\Build-App.ps1
.\tools\Build-Receiver.ps1
```

The root Android module is a controller library and builds an AAR. The build scripts fetch the pinned Open Headunit source, apply the included patch and produce matching arm64-v8a debug APKs at `.tooling/Teslink-1.4.4-debug.apk` and `.tooling/Teslink-Receiver-1.4.4-debug.apk`. Both packages must be signed with the same locally generated debug key to communicate over their signature-protected channel. From an environment with the Android platform tools on PATH, install them with `adb install -r -t <apk-path>`. The PowerShell scripts support `-Offline` after the required dependencies are cached. See [receiver build details](third_party/open-headunit/README.md).

Run the controller checks and the [device validation checklist](TESTING.md) when modifying the code. Physical behavior depends on your phone, Android version, Android Auto version and Tesla browser. Carry out browser video and interactive projection tests while parked and respect the vehicle's restrictions.

## Documentation

- [Phone compatibility and AI adaptation guide](DEVICE_COMPATIBILITY.md)
- [Architecture](ARCHITECTURE.md)
- [Testing and validation](TESTING.md)
- [Troubleshooting](TROUBLESHOOTING.md)
- [Tesla browser diagnostics](TESLA_BROWSER_REPORT.md)
- [Roadmap](ROADMAP.md)
- [License and external-code inventory](LICENSE_NOTICES.md)

## License

The linked Teslink work follows [AGPL-3.0-or-later](LICENSE), including the modified Open Headunit integration. Preserve upstream attribution and bundled notices when adapting or redistributing it. The [release](https://github.com/lmribeiro/Teslink/releases/tag/v1.4.4) includes the native source archives, build configuration and dependency notices. See the [receiver inventory](third_party/open-headunit/README.md).
