# Testing Teslink

The included tests and browser fixtures exercise networking, connection lifecycle, consent, ownership, projection and UI layout. A successful build alone does not establish compatibility with a particular physical device.

## Automated checks

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

The native test suite is under `app/src/test/java/`. The browser fixtures are under `app/src/test/browser/`. The receiver's headless tests are in `third_party/open-headunit/headless/test/`.

## Physical-device checklist

Run the following on the phone and, for vehicle tests, with the Tesla parked.

1. Install both matching locally signed APKs. Verify manual hotspot control and manual Phone Mode first.
2. Select the intended paired car and grant the necessary Android permissions. Enable each automatic action independently and test start, stop, disconnect grace and reconnect cancellation. Verify pre-existing manual sessions are preserved.
3. Test locked and unlocked startup, background activity, screen-off behavior and a denied or revoked Accessibility permission. Unsupported or ambiguous Settings screens should require manual control.
   On compatible Android builds, also test direct hotspot start and stop while locked with Modify system settings allowed, disconnect cleanup, reconnect during shutdown, permission revocation and release of temporary wake locks.
   On a Portuguese Xiaomi, confirm that **PA Móvel** works without unlocking. After the trip ends, turn off the hotspot. Enable **Use Control centre while locked**, tap **Test start while locked** and lock the phone within ten seconds. Confirm Wi-Fi tethering starts with the keyguard still locked and remains under manual control. With no clients using the connection, repeat using **Test stop while locked** and verify tethering stops.
   After each successful shortcut tap, check that Control centre closes and the phone stays locked. If the panel closes on its own or the user unlocks or changes windows, Teslink must not navigate back.
   Enable **Stop after disconnect** and connect the selected Tesla over classic Bluetooth with the phone locked. Check that sharing starts and stops once after the configured delay. Repeat with a reconnect during the delay, a pre-existing hotspot and **Stop after disconnect** disabled. Each should keep sharing active.
4. Connect a second device to the hotspot. Test `http://169.254.77.1:8765/` after VPN approval and verify the launcher and health endpoint. Check the ordinary hotspot address as a diagnostic control.
5. Test Tesla browser projection, touch, reconnect, audio, viewport changes and session switching on the parked car. Stop projection and verify the receiver, server and local route retire.
6. Exercise the supported browser codec and DRM demonstration diagnostics separately from provider account playback. Respect the vehicle's playback restrictions.
7. Test a new installation with default settings and an in-place update with synthetic settings. Check the small-screen and increased-font layouts.

Record only non-identifying outcomes, app/OS versions and relevant sanitized error messages. Review diagnostics before sharing them.
