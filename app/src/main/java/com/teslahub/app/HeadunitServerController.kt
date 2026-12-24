package com.teslahub.app

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

// Connecting to test the port can consume Android Auto's only session. Never listen or connect.
internal fun headunitPortFree(port: Int = 5277): Boolean = try {
    Socket().use {
        it.reuseAddress = true
        it.bind(InetSocketAddress("127.0.0.1", port))
    }
    true
} catch (_: IOException) { false } catch (_: SecurityException) { false }

/** Uses the same permission-protected service as hotspot assistance, with separate consent. */
object HeadunitServerController {
    internal var detail = "Headunit server control is manual"
    private var unlockDeadline = 0L
    private var checkingPort = false

    fun onUnlock(context: Context) {
        // A brief Accessibility rebind or an active hotspot request can delay the check.
        unlockDeadline = if (HubPreferences(context).startHeadunitOnUnlock) SystemClock.elapsedRealtime() + 20_000 else 0L
    }

    // Let the regular trip and hotspot actions run first. Their completion signals resume this check.
    fun resumeUnlockCheck(context: Context) {
        if (unlockDeadline == 0L || checkingPort) return
        val app = context.applicationContext
        if (!eligibleForUnlock(app)) { unlockDeadline = 0L; return }
        if (HotspotController.busy || !available(app)) return
        checkingPort = true
        thread(name = "Teslink-headunit-check") {
            val free = headunitPortFree()
            Handler(Looper.getMainLooper()).post {
                checkingPort = false
                if (!eligibleForUnlock(app)) { unlockDeadline = 0L; return@post }
                if (free && (HotspotController.busy || !available(app))) return@post
                unlockDeadline = 0L
                if (!free) {
                    android.util.Log.i("TeslaHubHeadunit", "Unlock check skipped: port in use or unavailable")
                } else {
                    HotspotController.service?.requestHeadunit(HeadunitAction.UNLOCK) {}
                }
            }
        }
    }

    private fun eligibleForUnlock(context: Context) = SystemClock.elapsedRealtime() < unlockDeadline &&
        HubPreferences(context).startHeadunitOnUnlock && !PhoneUnlockMonitor.locked(context) &&
        !AndroidAutoController.teslaActive() && !AndroidAutoController.phoneActive()

    fun available(context: Context) = DriveAssistance.state(context, HubPreferences(context).headunitAssistanceApproved) == DriveAssistanceState.READY
    fun setup(activity: Activity, done: () -> Unit = {}) {
        AlertDialog.Builder(activity).setTitle("Manage Android Auto's server")
            .setMessage("Teslink uses Android Auto settings to start and stop the headunit server. It stops the server after each session unless you enable Start server on unlock. A server you start manually stays under your control.\n\nThis uses the same Drive assistance service as hotspot control. It checks only the settings screen during the action, does not collect screen content, does not operate Waze or Spotify, and needs an unlocked phone. You can turn this feature off here. Android Auto developer settings must already be enabled.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Enable assistance") { _, _ ->
                HubPreferences(activity).apply { headunitAssistanceApproved = true; manageHeadunitServer = true }
                if (HotspotController.service == null) activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                done(); DriveEvents.changed(activity)
            }.show()
    }
    fun start(context: Context, automatic: Boolean, done: (String?) -> Unit) {
        val prefs = HubPreferences(context)
        if (!prefs.manageHeadunitServer) { done(null); return }
        val problem = when {
            !available(context) -> DriveAssistance.problem(context, prefs.headunitAssistanceApproved)
            HotspotController.busy -> "Settings assistance is busy; try again"
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked -> "Unlock the phone to start Android Auto's server"
            else -> null
        }
        if (problem != null) { detail = problem; done(problem); return }
        if (prefs.headunitServerOwned) prefs.headunitServerAutomatic = automatic
        HotspotController.service!!.requestHeadunit(if (automatic) HeadunitAction.TESLA else HeadunitAction.SESSION, done)
    }
    fun stopOwned(context: Context, done: (String?) -> Unit) {
        val prefs = HubPreferences(context)
        if (!prefs.headunitServerOwned) { done(null); return }
        val problem = when {
            !available(context) -> "Headunit server cleanup pending · enable Drive assistance or stop it manually"
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked -> "Headunit server cleanup pending · unlock your phone"
            HotspotController.busy -> "Settings assistance is busy; cleanup will retry"
            else -> null
        }
        if (problem != null) { detail = problem; done(problem); return }
        HotspotController.service!!.requestHeadunit(HeadunitAction.STOP, done)
    }
    fun snapshot(context: Context) = JSONObject().put("managed", HubPreferences(context).manageHeadunitServer)
        .put("startOnUnlock", HubPreferences(context).startHeadunitOnUnlock)
        .put("assistanceReady", available(context)).put("owned", HubPreferences(context).headunitServerOwned).put("detail", label(context))
    fun label(context: Context): String = when {
        !HubPreferences(context).manageHeadunitServer -> "Headunit server control is manual"
        !available(context) -> DriveAssistance.problem(context, HubPreferences(context).headunitAssistanceApproved).orEmpty()
        detail == "Headunit server control is manual" -> "Server starts with Android Auto"
        else -> detail
    }
}
