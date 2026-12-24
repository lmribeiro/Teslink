package com.teslahub.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import com.teslahub.app.LockedHotspotPolicy.PanelAction

/** One opt-in change using the hotspot tile that HyperOS already exposes on the lock screen. */
internal class LockedHotspotTask(private val service: HotspotAccessibilityService) {
    private val handler = Handler(Looper.getMainLooper())
    private val power get() = service.getSystemService(PowerManager::class.java)
    private class Request(val enable: Boolean, val automatic: Boolean, val done: (String?) -> Unit) {
        val action = if (enable) "start" else "stop"
        val source = if (enable) HotspotAssistance.State.OFF else HotspotAssistance.State.ON
        val desired = if (enable) HotspotAssistance.State.ON else HotspotAssistance.State.OFF
        val deadline = SystemClock.elapsedRealtime() + 10_000
        var wake: PowerManager.WakeLock? = null
        var opened = false
        var clicked = false
        var closeAttempts = 0
        var stage = "wake"
        var target: Pair<Int, Rect>? = null
    }
    private var pending: Request? = null
    val busy get() = pending != null
    private var test: Runnable? = null

    fun scheduleTest(enable: Boolean) {
        cancelTest()
        test = Runnable {
            test = null
            if (!HotspotController.busy && !HubRuntime.carConnected && PhoneUnlockMonitor.locked(service))
                request(enable, automatic = false) {}
            else Log.i(TAG, "Locked test skipped: busy, connected or not locked")
        }.also { handler.postDelayed(it, 10_000) }
    }

    private fun cancelTest() {
        test?.let(handler::removeCallbacks)
        test = null
    }

    private fun allowed(r: Request): Boolean {
        val prefs = HubPreferences(service)
        if (!supported || !prefs.hotspotAutomationApproved || !prefs.lockedHotspotTile ||
            HotspotController.service !== service || !PhoneUnlockMonitor.locked(service)) return false
        if (!r.automatic && prefs.tripActive) return false
        if (!r.enable) {
            if (r.automatic && (!prefs.automationEnabled || !prefs.autoHotspotEnabled)) return false
            return LockedHotspotPolicy.allowStop(r.automatic, prefs.automaticHotspotOwned, prefs.stopOnDisconnect,
                HubRuntime.carConnected, prefs.tripActive)
        }
        return LockedHotspotPolicy.allowStart(r.automatic, prefs.automationEnabled, prefs.autoHotspotEnabled,
            HubRuntime.carConnected, prefs.suppressed(DriveActionGate.Action.HOTSPOT))
    }

    @Suppress("DEPRECATION")
    fun request(enable: Boolean, automatic: Boolean, done: (String?) -> Unit) {
        cancelTest()
        val r = Request(enable, automatic, done)
        pending = r
        if (!allowed(r)) { finish("Locked hotspot ${r.action} cancelled"); return }
        when (HotspotAssistance.state(service)) {
            r.desired -> { finish(null); return }
            r.source -> Unit
            else -> { finish(UNCONFIRMED); return }
        }
        HubRuntime.hotspotDetail = if (enable) "Turning hotspot on…" else "Turning hotspot off…"
        DriveEvents.changed(service)
        try {
            // No Activity over the keyguard. A brief wake lets System UI present its own controls.
            val flags = if (power.isInteractive) PowerManager.PARTIAL_WAKE_LOCK
                else PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
            r.wake = power.newWakeLock(flags, "Teslink:HotspotTile").apply { acquire(11_000) }
        } catch (_: SecurityException) { finish(UNCONFIRMED); return }
        handler.postDelayed(tick, 350)
    }

    private val tick = object : Runnable {
        override fun run() {
            val r = pending ?: return
            try {
                if (r.closeAttempts > 0) closePanel(r) else advance(r)
            } catch (_: SecurityException) { finish(UNCONFIRMED) }
            if (pending === r) handler.postDelayed(this, if (r.closeAttempts > 0) 450 else 300)
        }
    }

    private fun advance(r: Request) {
        val state = HotspotAssistance.state(service)
        if (state == r.desired) {
            if (r.enable && r.clicked) HubPreferences(service).automaticHotspotOwned = r.automatic
            if (r.clicked) closePanel(r) else finish(null)
            return
        }
        if (SystemClock.elapsedRealtime() >= r.deadline) { finish(UNCONFIRMED); return }
        if (r.clicked) return // Wait for the tethering broadcast. Never toggle twice.
        val previous = r.target
        r.target = null
        if (!allowed(r)) { finish("Locked hotspot ${r.action} cancelled"); return }
        if (state != r.source || !power.isInteractive) return
        if (!r.opened) {
            r.stage = "panel"
            r.opened = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            if (!r.opened) finish(UNCONFIRMED)
            return
        }
        val root = systemRoot() ?: return
        r.stage = "panel"
        val panel = panel(root) ?: return
        r.stage = "shortcut"
        val tile = shortcut(panel) ?: return
        val blockedBy = when {
            !tile.isVisibleToUser -> "hidden"
            !tile.isEnabled -> "disabled"
            tile.actionList.none { it.id == AccessibilityNodeInfo.ACTION_CLICK } -> "noClickAction"
            !LockedHotspotPolicy.tileMatchesSource(r.enable, tile.isCheckable, tile.isChecked) -> "stateMismatch"
            else -> null
        }
        if (blockedBy != null) { r.stage = blockedBy; return }
        val bounds = Rect().also(tile::getBoundsInScreen)
        val panelBounds = Rect().also(panel::getBoundsInScreen)
        val screen = service.resources.displayMetrics
        r.stage = "position"
        if (bounds.isEmpty || !panelBounds.contains(bounds) ||
            !Rect(0, 0, screen.widthPixels, screen.heightPixels).contains(bounds)) return
        r.target = root.windowId to bounds
        if (previous != r.target) return
        if (SystemClock.elapsedRealtime() >= r.deadline || !allowed(r) ||
            HotspotAssistance.state(service) != r.source) return
        // HyperOS advertises ACTION_CLICK on a non-clickable switch but rejects it.
        // Choose one method before dispatch. Never send a second tap after a stale event.
        r.stage = if (tile.isClickable) "click" else "tap"
        r.clicked = if (tile.isClickable) tile.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else tapShortcut(r, bounds)
        if (!r.clicked) { finish(UNCONFIRMED); return }
        r.stage = "confirmation"
    }

    private fun tapShortcut(r: Request, bounds: Rect): Boolean {
        val capabilities = service.serviceInfo?.capabilities ?: return false
        if (capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES == 0 ||
            service.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled ||
            !PhoneUnlockMonitor.locked(service) || !power.isInteractive) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val stroke = GestureDescription.StrokeDescription(path, 0, ViewConfiguration.getTapTimeout().toLong())
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCancelled(gestureDescription: GestureDescription) {
                if (pending !== r || r.closeAttempts > 0) return
                // A cancelled gesture must never claim a hotspot the user turned on.
                r.clicked = false
                r.stage = "cancelled"
                finish(if (HotspotAssistance.state(service) == r.desired) null else UNCONFIRMED)
            }
        }
        return service.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, handler)
    }

    // HyperOS can accept the shade command while leaving Control centre open.
    // Give it time to animate, then use Back only on the same visible shortcut.
    private fun closePanel(r: Request) {
        try {
            val prefs = HubPreferences(service)
            if (Build.VERSION.SDK_INT < 31 || SystemClock.elapsedRealtime() >= r.deadline || !power.isInteractive ||
                !PhoneUnlockMonitor.locked(service) || HotspotController.service !== service ||
                !prefs.hotspotAutomationApproved || !prefs.lockedHotspotTile) {
                finish(null); return
            }
            val root = systemRoot()
            val tile = root?.let(::panel)?.let(::shortcut)
            val sameWindow = root != null && root.windowId == r.target?.first
            val visible = tile != null && tile.isVisibleToUser && Rect().also(tile::getBoundsInScreen) == r.target?.second
            val action = LockedHotspotPolicy.panelAction(r.closeAttempts, PhoneUnlockMonitor.locked(service), sameWindow, visible)
            if (action == PanelAction.FINISH) {
                Log.i(TAG, "Panel check: attempts=${r.closeAttempts}, sameWindow=$sameWindow, shortcutVisible=$visible")
                finish(null); return
            }
            r.closeAttempts++
            service.performGlobalAction(if (action == PanelAction.DISMISS)
                AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE else AccessibilityService.GLOBAL_ACTION_BACK)
        } catch (_: SecurityException) {
            // Tethering was already confirmed. Panel cleanup cannot undo that result.
            finish(null)
        }
    }

    private fun systemRoot(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName?.toString() != SYSTEM_UI) return null
        // The panel replaces the keyguard inside the same System UI window. Only
        // Settings events are subscribed, so do not rely on a cached lock screen.
        if (Build.VERSION.SDK_INT >= 33) service.clearCachedSubtree(root)
        return root.takeIf { it.refresh() && it.packageName?.toString() == SYSTEM_UI }
    }

    private fun shortcut(panel: AccessibilityNodeInfo) =
        (0 until panel.childCount).mapNotNull(panel::getChild).singleOrNull {
            isSystemControl(it) && it.className?.toString() == "android.widget.Switch" &&
                LockedHotspotPolicy.labelMatches(it.contentDescription?.toString())
        }

    // On HyperOS the hotspot switch has no view ID. Its parent identifies the panel.
    private fun panel(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (root.packageName?.toString() != SYSTEM_UI) return null
        return (0 until root.childCount).mapNotNull(root::getChild).singleOrNull {
            it.viewIdResourceName == "miui.systemui.plugin:id/main_panel_container" && isSystemControl(it)
        }
    }

    private fun isSystemControl(node: AccessibilityNodeInfo) =
        node.packageName?.toString() == SYSTEM_UI || node.packageName?.toString() == "miui.systemui.plugin"

    fun cancelAutomaticStart() {
        val r = pending ?: return
        if (r.enable && r.automatic && !r.clicked) finish("Hotspot start cancelled")
    }

    fun disconnect() {
        cancelTest()
        finish(if ((pending?.closeAttempts ?: 0) > 0) null else "Hotspot assistance disconnected")
    }

    private fun finish(error: String?) {
        val r = pending ?: return
        pending = null
        handler.removeCallbacks(tick)
        r.wake?.let { if (it.isHeld) it.release() }
        if (error == null && !r.enable) HubPreferences(service).automaticHotspotOwned = false
        Log.i(TAG, "Locked ${r.action}: automatic=${r.automatic}, stage=${r.stage}, clicked=${r.clicked}, confirmed=${error == null}, locked=${PhoneUnlockMonitor.locked(service)}")
        HubRuntime.hotspotDetail = error ?: when {
            !r.enable -> "Hotspot is off"
            r.clicked -> "Hotspot is on"
            else -> "Hotspot was already on"
        }
        if (error != null && r.enable && !r.clicked && r.automatic && !PhoneUnlockMonitor.locked(service) &&
            HotspotController.service === service && HubRuntime.carConnected) {
            // Unlock raced the tile check. Reuse normal trip and consent checks without another tile attempt.
            HotspotController.request(service, true, true, r.done)
        } else r.done(error)
        DriveEvents.changed(service)
        DriveEvents.engineChanged(service, hotspotStopped = error == null && !r.enable)
    }

    companion object {
        private const val TAG = "TeslaHubHotspot"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val UNCONFIRMED = "Locked hotspot change could not be confirmed. Unlock to retry."
        val supported = Build.VERSION.SDK_INT >= 31 && Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)
    }
}
