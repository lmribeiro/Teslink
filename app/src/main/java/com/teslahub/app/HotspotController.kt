package com.teslahub.app

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Prefer direct app-permission tethering; retain the approved unlocked Settings fallback. */
object HotspotController {
    internal var service: HotspotAccessibilityService? = null
    val busy: Boolean get() = DirectHotspot.busy || service?.busy == true
    // Readiness comes from Android's actual permission-protected connection.
    // UI automation tools can temporarily suppress/unbind Accessibility services.
    fun available(context: Context): Boolean = DirectHotspot.available(context) || settingsAvailable(context)
    fun canRunLocked(context: Context) = DirectHotspot.available(context)
    private fun settingsAvailable(context: Context) = DriveAssistance.state(context, HubPreferences(context).hotspotAutomationApproved) == DriveAssistanceState.READY
    fun setup(activity: Activity) {
        DirectHotspot.setup(activity)
    }
    fun setupSettingsFallback(activity: Activity) {
        AlertDialog.Builder(activity).setTitle("Optional hotspot assistance")
            .setMessage("Teslink briefly opens OPPO Settings and changes only Personal Hotspot during a requested action. It stays idle otherwise, does not collect screen content and cannot unlock the phone.\n\nEnable Teslink · Drive assistance in Accessibility settings. This approves hotspot assistance only; Android Auto settings assistance has a separate opt-in.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Open Accessibility settings") { _, _ ->
                HubPreferences(activity).hotspotAutomationApproved = true
                activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.show()
    }
    fun request(context: Context, enable: Boolean, automatic: Boolean, done: (String?) -> Unit = {}) {
        val prefs = HubPreferences(context)
        if (automatic && !enable && !prefs.automaticHotspotOwned) { done(null); return }
        val error = when {
            automatic && enable && (!prefs.automationEnabled || !prefs.autoHotspotEnabled || !HubRuntime.carConnected || prefs.suppressed(DriveActionGate.Action.HOTSPOT)) -> "Hotspot start cancelled"
            busy -> "A hotspot or Settings change is already in progress"
            DirectHotspot.available(context) -> null
            !settingsAvailable(context) -> DriveAssistance.problem(context, prefs.hotspotAutomationApproved)
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked -> "Unlock the phone, or allow direct hotspot control in Mobile Hotspot settings"
            else -> null
        }
        if (error != null) { HubRuntime.hotspotDetail = error; DriveEvents.changed(context); done(error); return }
        if (DirectHotspot.available(context)) DirectHotspot.request(context, enable, automatic, done)
        else service!!.request(enable, automatic, done)
    }
    fun cancelAutomaticStart() { service?.cancelAutomaticStart() }
    fun manual(activity: Activity, on: Boolean) {
        val prefs = HubPreferences(activity)
        if (!on && (HubRuntime.carConnected || HubRuntime.shutdownAtElapsedMillis != null)) {
            prefs.suppress(DriveActionGate.Action.HOTSPOT)
            cancelAutomaticStart()
        }
        // A manual request takes ownership, including a trip through OEM Settings.
        prefs.automaticHotspotOwned = false
        if (available(activity)) { request(activity, on, false); return }
        HubRuntime.hotspotDetail = DriveAssistance.problem(activity, HubPreferences(activity).hotspotAutomationApproved).orEmpty()
        android.widget.Toast.makeText(activity, "Drive assistance unavailable. Turn Personal Hotspot ${if (on) "on" else "off"} in Settings.", android.widget.Toast.LENGTH_LONG).show()
        try { activity.startActivity(HotspotAssistance.settingsIntent(activity)) } catch (_: Exception) { DriveEvents.changed(activity) }
    }
    fun stopAutomatic(context: Context) {
        // Serialize both cleanup tasks even when the Bluetooth monitor has been disabled.
        if (busy) { stopPendingContext = context.applicationContext; return }
        request(context, false, true)
    }
    private var stopPendingContext: Context? = null
    internal fun settingsFinished() {
        if (busy) return
        val context = stopPendingContext ?: return
        stopPendingContext = null
        val prefs = HubPreferences(context)
        if (!prefs.automationEnabled || !prefs.autoHotspotEnabled || !HubRuntime.carConnected)
            request(context, false, true)
    }
    fun label(context: Context): String = when {
        DirectHotspot.busy -> HubRuntime.hotspotDetail
        DirectHotspot.available(context) -> DirectHotspot.label(context)
        service?.busy == true -> HubRuntime.hotspotDetail
        !available(context) -> DriveAssistance.problem(context, HubPreferences(context).hotspotAutomationApproved).orEmpty()
        HubRuntime.hotspotDetail == "Hotspot is off" -> "Last confirmed off in Settings"
        HubRuntime.hotspotDetail == "Hotspot is on" -> "Last confirmed on in Settings"
        HubPreferences(context).automaticHotspotOwned -> "Started automatically for this Tesla"
        else -> HubRuntime.hotspotDetail.takeIf { it.startsWith("Unlock") || it.contains("could not") }
            ?: "Manual control available"
    }
}
