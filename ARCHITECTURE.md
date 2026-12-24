# Teslink architecture

## Tesla browser projection

The headless receiver streams timestamped Android Auto H.264 through the signature-protected pipe. The frames WebSocket subprotocol sends the AVC configuration and length-prefixed pictures to WebCodecs. WebGL draws frames onto a viewport-sized canvas. Canvas 2D handles missing WebGL and context loss. For Baseline AVC, a bundled WebAssembly worker can decode on the local HTTP origin. The MP4 subprotocol remuxes the same pictures for the MSE fallback. Older viewers without a subprotocol receive video-only MP4 framing.

Canvas playback keeps up to 24 MiB, 3,600 pictures or 120 seconds of compressed history. Seeking decodes from a retained keyframe. The viewport and measured render load determine canvas resolution and presentation cadence. The capture target is 720p30. Input is enabled only on the current live picture. An authorized browser can submit bounded scalar playback diagnostics.

Bluetooth is the default audio output. When browser audio is selected before session startup, the receiver advertises PCM media, speech and system sinks. The two apps negotiate PCM forwarding through the existing pipe. Web Audio schedules those tracks against the video timestamp origin and cancels outstanding audio on pause, seek and disconnect.

The default launcher view automatically opens projection. A same-origin launch POST from the active Wi-Fi tether subnet claims the first browser session and starts or joins the receiver. An address-bound HttpOnly cookie authorizes subsequent stream and input requests. Stopping the launcher or choosing Switch browser revokes the cookie. The stream endpoint checks the request origin. HTTP and WebSocket traffic on the verified link-local route is cleartext. A production TLS path requires a trusted hostname resolving to the phone from the car or a supported way to provision trust on that browser. [CA/Browser Forum TLS requirements](https://cabforum.org/working-groups/server/baseline-requirements/requirements/)

## Phase B headless receiver

The app still embeds the Phone Mode renderer. The headless build uses the same pinned Open Headunit protocol engine under package com.teslahub.receiver. Its manifest registers the receiver foreground service and requires a signature permission. The Binder control channel also verifies the controller package and signing UID. Teslink and the receiver exchange versioned lifecycle commands and fixed-size scalar diagnostics. The receiver retires its session when the controller unbinds.

AndroidAutoController admits one projection mode at a time. The Tesla receiver opens Android Auto's developer server at localhost port 5277, completes the existing handshake and starts protocol reads from the service. The service publishes a fixed 1280 × 720, 30 FPS, 200 DPI H.264 target. The transport grants video focus directly, and its assembled H.264 units go to an in-memory evidence counter before any decoder. The counter tracks access units, picture units, SPS, PPS, IDR frames, and whether the device was locked and the display off when a picture arrived.

A ready developer server can accept a headless session without a visible Android activity. Android controls background foreground-service startup, and the existing device approval and Settings helper remain subject to that policy. The receiver reports whether TCP startup or protocol/video startup was incomplete. See [device validation](TESTING.md) and [Android foreground-service startup rules](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).

## Phase A deployment

The controller is a library in the Open Headunit application and uses its direct phone engine. The separate APK with package `com.teslahub.receiver` handles the Tesla protocol session.

```mermaid
flowchart LR
 B[Selected Tesla classic Bluetooth] --> M[AutomationService]
 M -->|hotspot enabled| H[Direct tethering or Settings assistance]
 M -->|Tesla mode enabled| N[NetworkControl]
 U[Manual controls] --> H
 U --> N
 U --> P[AndroidAutoController]
 P --> R[Open Headunit phone receiver]
 A[Android Auto at localhost port 5277] --> R
 R --> D[Landscape display and native touch]
 R --> O[Android media output]
 N --> S[Local HTTP server and per-app VPN route]
 S --> T[Tesla browser launcher and diagnostics]
```

## Connection lifecycle

TeslaBluetoothMonitor observes classic ACL, A2DP, HFP and adapter changes for the selected device. AutomationService applies the existing master switch and independent hotspot and Tesla flags. Boot and app replacement recheck the saved opt-in. The phone receiver has no Bluetooth start or stop action. Direct hotspot control can run while locked. The scoped Settings fallback can wait for unlock without delaying the browser server.

ConnectionSession uses elapsed time, with its active flag and disconnect timestamp saved against the Android boot count. Reconnect cancels pending shutdown. Manual stops suppress the individual action through the trip, including settings refresh and service recreation. Automatic cleanup checks ownership. A manual or preexisting hotspot and a manually started browser launcher survive disconnect. Android and ColorOS can still terminate or block services. Device qualification is recorded separately.

## Local launcher

HubService binds private physical interfaces. LocalRouteService adds 169.254.77.1/32 for this app and that one destination. Both use LocalHttpServer on port 8765 with the existing Host, Origin and local subnet checks. Starting the local route requires previous VPN consent and checks for an existing VPN. The normal tethering path supplies the car’s internet. The page serves local assets and reports browser capabilities and heartbeats. Receiver diagnostics contain scalar state. Video and input endpoints require a paired session. [Android VPN service and route behavior](https://developer.android.com/develop/connectivity/vpn)

## Hotspot assistance

DirectHotspot prefers Android's request-based TetheringManager interface when it is available and the user allows Modify system settings. It controls only Wi-Fi internet sharing and confirms the observed tether interface state. Requests have a bounded deadline, and a partial wake lock covers only an active request or a pending shutdown countdown for a hotspot owned by Teslink. Reconnect cancels cleanup or queues a fresh start after an in-flight stop. Missing permission or unavailable interfaces fall back to unlocked Settings assistance. Android error 14 or a security exception disables direct control for the current process until the user reopens permission setup. An approved Settings request rechecks the lock and trip before continuing.

Optional, individually approved Accessibility service, protected by BIND_ACCESSIBILITY_SERVICE. No exported request channel. XML filters events to com.android.settings, com.oplus.wirelesssettings and com.google.android.projection.gearhead. Hotspot and headunit tasks require separate consent and package checks before reading the pending task's Settings root. The service performs no idle screen inspection, credential collection or remote screen transport. Logs contain action outcomes only, never screen content.

On Xiaomi, a separate opt-in allows locked hotspot changes via Control centre. The service opens Quick Settings and requires a unique PA Móvel switch in the HyperOS panel. Two consecutive checks must agree on the window and visible bounds. When HyperOS reports a non-clickable switch that advertises a click action, the service uses its gesture capability for one tap at the centre of those bounds. It rechecks the lock, consent, trip and tethering state before acting. It never dismisses the keyguard or taps twice. Android must confirm the requested tethering state.

Only an automatic off-to-on transition gives Teslink cleanup responsibility for the current Android boot. A locked automatic stop requires an owned hotspot, Stop after disconnect, an expired disconnect delay and no new trip. A reconnect before the tap cancels the stop. A reconnect after the tap can restart sharing when Android confirms the stop. Explicit local tests require the trip to have ended and start no projection. Only an explicit stop test can use the shortcut to stop a manual hotspot.

The OPPO/ColorOS layout uses the Hotspot pessoal row, main com.oplus.wirelesssettings:id/switchWidget and Definições do hotspot page marker. It also recognizes English labels. The Portuguese Xiaomi layout requires a unique Ponto de Acesso Móvel title and Configurar Ponto de Acesso Móvel marker in com.android.settings. Only the main row's android:id/checkbox qualifies. Both layouts exclude auto-off, USB, Bluetooth and Ethernet switches. Each request clicks at most once and waits up to 12 seconds for confirmation. Unknown layouts stay manual. See [the device compatibility guide](DEVICE_COMPATIBILITY.md) for adapting the matcher.

An unclicked automatic request cancels on disconnect/feature disable; a dispatched click is observed to retain ownership. Off-to-on automatic confirmation stores ownership. Preexisting hotspot and manual controls stay manual. External manual off/on during an owned session cannot be inferred without continuously observing Settings; use Teslink manual controls to take ownership or disable automation first. When direct tethering is unavailable, the Settings fallback waits for unlock.

## Receiver and battery

Internal activity applies landscape, hardware H.264, selected resolution/FPS/DPI and actual usable phone geometry. Default720p / 30 FPS / 200 DPI. Screen-awake follows the projection-only preference. Music/guidance use ordinary media output. Configured sinks/advertised FPS are not proof of audible playback or measured FPS.

Receiver boot/USB/Wi-Fi/Bluetooth startup paths and external automation are disabled/private, so the manual phone control owns receiver startup. Loopback sessions avoid receiver Wi-Fi performance locks and duplicate receiver GPS service. No controller standby wake lock or recurring idle work; active display/GPS/data/video/hotspot still consume power. Battery savings are unmeasured.

The inspected Android Auto 17.7 supported same-phone path requires its developer server at127.0.0.1:5277. [Upstream guidance](https://headunit.andrerinas.com/guides/wireless/) documents17.4+ dependence. No supported server-free startup is established. No private Google components are invoked.

## Headunit-server lifecycle

**Start server on unlock** is a separate opt-in under server management. After a confirmed unlock, the controller gives projection and hotspot tasks priority. It checks TCP port 5277 by binding and immediately closing an unconnected loopback socket. A test connection could consume Android Auto's only session. A busy or unavailable port skips the settings action. If the port is free, the existing menu transaction verifies the command before starting the server. The unlock action does not start projection or require a car connection. While enabled it defers cleanup between trips. Ownership is valid only for the current Android boot.

Separate optional approval extends the same service to Android Auto Settings only. A public APPLICATION_PREFERENCES intent opens the landing page. Two exact page markers are required before opening More options. Exact Portuguese/English start/stop commands are recognized; one click is followed by menu dismissal and reopening to confirm the opposite command. Unknown/ambiguous menus fail safely. A 20-second request timer runs only during this action, and the helper never navigates developer settings, accepts terms or operates projection apps.

The phone start checks for a busy Settings helper before preparing the headunit server. An off-to-on command retains cleanup responsibility even if confirmation is interrupted. Preexisting manual servers are not claimed. Generation guards reject cancelled/delayed startup. A failed startup or explicit stop gracefully closes the receiver first; connected/service-running evidence prevents premature server shutdown. The receiver's final destroy event triggers cleanup even with the Bluetooth monitor off. A bounded shutdown check stops after ten seconds, with no idle polling. Permission/lock failures preserve ownership and report pending manual/unlock recovery. Unlock and service reconnection retry cleanup. Manual receiver sessions survive car disconnection.

## UI and evidence

Version1.0.2 checks the app's own enabled Accessibility entry using AccessibilityManager, separately from the live same-process service reference and each task's consent. Disabled, enabled-but-disconnected, approval-required and unavailable states remain distinct. A home repair card and notification action open a human-operated permission recovery flow through public Accessibility settings. Standard mode never writes secure Accessibility settings. ContentObserver notifications refresh status while the home UI/monitor is active; there is no new idle timer. Service reconnection uses the existing settings-change event to retry eligible car actions. Diagnostics add system enabled/bound evidence and local connection/unbind timestamps without recording screen content or other services.

Manual server options explicitly bypass managed server preparation for one manual receiver start, preserving saved automatic preferences. The user starts/stops Google's server through its Settings menu. Hotspot manual controls open Settings with an instruction when the helper is unavailable. In standard mode, force-stop recovery requires opening the app and personally re-enabling Accessibility.

ForceStopRecovery requires a separate opt-in. A one-time USB development grant of WRITE_SECURE_SETTINGS is distinct from the existing Accessibility consent and from the in-app recovery opt-in (off by default). MainActivity checks public ApplicationExitInfo once per foreground process launch on Android 11+. A new USER_REQUESTED exit must carry a recognizable force-stop description; the OPPO format "stop <own package> due to from pid" is accepted, and unknown descriptions stay manual. Recovery requires both task consent and a prior real service connection recorded during this installation. Durable exit consumption precedes secure writes, preventing replay after ordinary permission changes. It re-reads and merges only its own component into the existing list. Global-off with unrelated configured services is left to a human decision. Writes never imply READY; only actual Android binding does. No commands/parameters are exported and no background recovery loop exists. The setup card can disable recovery and copy USB grant/revoke commands; turning the feature off does not revoke the separate system grant. It cannot execute while force-stopped. Missing/revoked grant and service-list safeguards have unit coverage.

Native cards,48dp switches,52dp buttons, system/dark/light themes and responsive stacked/landscape layouts. Preferences in private SharedPreferences. Diagnostics are scalar local metadata excluding accounts, Bluetooth addresses, location, frames and network credentials; refresh only while visible.

The launcher can display phone-receiver diagnostics during manual projection. See [device validation](TESTING.md) and the [roadmap](ROADMAP.md) for projection and physical acceptance.
