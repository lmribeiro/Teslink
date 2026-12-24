package com.teslahub.app

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.Executor

/** Absolute Wi-Fi tethering commands under this app's WRITE_SETTINGS app-op. No shell/root helper. */
object DirectHotspot {
    private val handler = Handler(Looper.getMainLooper())
    private data class Access(val manager: Any, val request: Any, val start: Method, val stop: Method, val callback: Class<*>)
    private var inspected = false
    private var api: Access? = null
    // WRITE_SETTINGS can be allowed while the network service still refuses tethering.
    var changeDenied = false
        private set
    private data class Request(val context: Context, val enable: Boolean, val automatic: Boolean,
        val initiallyOn: Boolean?, val previouslyOwned: Boolean, val done: (String?) -> Unit,
        var observer: AutoCloseable? = null, var timeout: Runnable? = null, var wake: PowerManager.WakeLock? = null)
    private var pending: Request? = null
    val busy: Boolean get() = pending != null

    // The request overload is exposed by the supported OPPO/ColorOS Android 14 network module. The int
    // start overload is blocked. Do not exempt hidden APIs, lower target SDK or change policy.
    // On other builds, a missing interface leaves the existing unlocked Settings fallback.
    private fun access(context: Context): Access? {
        if (inspected) return api
        inspected = true
        if (Build.VERSION.SDK_INT < 30) return null
        api = try {
            val type = Class.forName("android.net.TetheringManager")
            val callback = Class.forName("android.net.TetheringManager\$StartTetheringCallback")
            val builder = Class.forName("android.net.TetheringManager\$TetheringRequest\$Builder")
            val request = builder.getMethod("build").invoke(builder.getConstructor(Int::class.javaPrimitiveType).newInstance(0))!!
            Access(context.applicationContext.getSystemService("tethering") ?: return null, request,
                type.getMethod("startTethering", request.javaClass, Executor::class.java, callback),
                type.getMethod("stopTethering", Int::class.javaPrimitiveType), callback)
        } catch (_: Exception) { null } catch (_: LinkageError) { null }
        return api
    }
    fun supported(context: Context) = access(context) != null
    fun permitted(context: Context): Boolean = try { Settings.System.canWrite(context) } catch (_: RuntimeException) { false }
    fun available(context: Context) = !changeDenied && supported(context) && permitted(context)
    private fun history(context: Context) = context.getSharedPreferences("teslink_direct_hotspot", Context.MODE_PRIVATE)

    fun setup(activity: Activity) {
        if (!supported(activity)) {
            Toast.makeText(activity, "Direct hotspot control is unavailable on this Android build. Use Settings assistance while unlocked.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(activity).setTitle("Hotspot while your phone is locked")
            .setMessage("Allow Teslink to modify system settings so it can start and stop your Wi-Fi hotspot directly, including while locked. It uses your existing hotspot name, password and internet-sharing settings.\n\nAndroid grants general system-settings access; this feature uses it only for Wi-Fi tethering. No screen unlock, Accessibility, root or extra background app is needed. Your auto-start switch and disconnect delay still apply.\n\nEnable the switch on the next screen. You can revoke this permission there at any time.")
            .setNegativeButton("Cancel", null).setPositiveButton("Open permission") { _, _ ->
                changeDenied = false
                try { activity.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}"))) }
                catch (_: RuntimeException) { Toast.makeText(activity, "Open phone Settings → Special app access → Modify system settings → Teslink", Toast.LENGTH_LONG).show() }
            }.show()
    }

    fun request(context: Context, enable: Boolean, automatic: Boolean, done: (String?) -> Unit) {
        val c = context.applicationContext
        val access = access(c)
        if (access == null || !permitted(c)) { done("Allow Modify system settings to control the hotspot while locked"); return }
        if (busy) { done("A hotspot change is already in progress"); return }
        val initial = observed(c)
        val request = Request(c, enable, automatic, initial, HubPreferences(c).automaticHotspotOwned, done)
        pending = request
        val keyguard = c.getSystemService(KeyguardManager::class.java)
        history(c).edit().putString("action", if (enable) "start" else "stop")
            .putLong("requestedAt", System.currentTimeMillis()).putBoolean("requestedLocked", keyguard.isKeyguardLocked)
            .putBoolean("requestedDeviceLocked", keyguard.isDeviceLocked).remove("error").apply()
        HubRuntime.hotspotDetail = if (enable) "Turning hotspot on…" else "Turning hotspot off…"
        if (initial == enable) { finish(request, null); return }
        try {
            // Screen-off CPU suspension must not interrupt this bounded operation.
            // Release on every completion; the timeout also bounds a process interruption.
            request.wake = c.getSystemService(PowerManager::class.java).newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "Teslink:HotspotChange").apply {
                setReferenceCounted(false); acquire(13_000)
            }
            request.observer = HotspotAssistance.observe(c) { check(request) }
            request.timeout = Runnable {
                check(request)
                if (pending === request) finish(request, "Hotspot change could not be confirmed; check phone Settings")
            }.also { handler.postDelayed(it, 12_000) }
            if (enable) {
                val callback = Proxy.newProxyInstance(access.callback.classLoader, arrayOf(access.callback)) { proxy, method, args ->
                    when (method.name) {
                        "onTetheringStarted" -> { check(request); null }
                        "onTetheringFailed" -> {
                            val code = args?.firstOrNull() as? Int
                            if (code == android.net.TetheringManager.TETHER_ERROR_NO_CHANGE_TETHERING_PERMISSION)
                                permissionDenied(request)
                            else finish(request, "Hotspot start failed (Android error $code); check tethering permission or carrier settings")
                            null
                        }
                        "hashCode" -> System.identityHashCode(proxy)
                        "equals" -> proxy === args?.firstOrNull()
                        "toString" -> "Teslink hotspot callback"
                        else -> null
                    }
                }
                access.start.invoke(access.manager, access.request, Executor { handler.post(it) }, callback)
            } else access.stop.invoke(access.manager, 0) // Wi-Fi only: never stop USB/Bluetooth tethering.
            check(request)
        } catch (e: Exception) {
            val cause = if (e is InvocationTargetException) e.cause else e
            if (cause is SecurityException) permissionDenied(request)
            else finish(request, "Direct hotspot change failed (${cause?.javaClass?.simpleName}); check phone Settings")
        } catch (_: LinkageError) { finish(request, "Direct hotspot control is unavailable on this Android build") }
        DriveEvents.changed(c)
    }
    private fun permissionDenied(request: Request) {
        if (pending !== request) return
        changeDenied = true
        HubPreferences(request.context).publish()
        finish(request, "Hotspot permission was denied by Android. Use Settings assistance or open phone Settings.")
    }
    private fun observed(context: Context): Boolean? = when (HotspotAssistance.state(context)) {
        HotspotAssistance.State.ON -> true
        HotspotAssistance.State.OFF -> false
        HotspotAssistance.State.UNKNOWN -> null
    }
    private fun check(request: Request) {
        if (pending === request && observed(request.context) == request.enable) finish(request, null)
    }
    private fun finish(request: Request, error: String?) {
        if (pending !== request) return // Late/duplicate callbacks cannot complete a different action.
        pending = null
        request.timeout?.let { handler.removeCallbacks(it) }
        request.observer?.close()
        val prefs = HubPreferences(request.context)
        if (error == null) prefs.automaticHotspotOwned = DirectHotspotPolicy.ownedAfterConfirmation(
            request.enable, request.automatic, request.initiallyOn, request.previouslyOwned)
        HubRuntime.hotspotDetail = error ?: if (request.enable) {
            if (!prefs.automaticHotspotOwned && request.automatic) "Hotspot was already on · kept under your control" else "Hotspot is on"
        } else "Hotspot is off"
        history(request.context).edit().putLong("finishedAt", System.currentTimeMillis())
            .putBoolean("confirmed", error == null).putString("error", error).apply()
        try {
            request.done(error)
            DriveEvents.changed(request.context)
            DriveEvents.engineChanged(request.context, hotspotStopped = error == null && !request.enable)
        } finally { request.wake?.let { if (it.isHeld) it.release() } }
    }
    fun label(context: Context): String = when {
        available(context) -> "Direct hotspot control · works while locked"
        changeDenied -> "Android denied direct control · unlock for Settings assistance"
        supported(context) -> "Allow Modify system settings for hotspot control while locked"
        else -> "Direct control unavailable · unlock for Settings assistance"
    }
    fun snapshot(context: Context): JSONObject {
        val h = history(context)
        return JSONObject().put("supported", supported(context)).put("modifySystemSettingsAllowed", permitted(context))
            .put("readyWhileLocked", available(context)).put("busy", busy).put("wakeLockHeld", pending?.wake?.isHeld == true)
            .put("lastAction", h.getString("action", null))
            .put("requestedAt", h.getLong("requestedAt", 0)).put("finishedAt", h.getLong("finishedAt", 0))
            .put("requestedLocked", h.getBoolean("requestedLocked", false))
            .put("requestedDeviceLocked", h.getBoolean("requestedDeviceLocked", false))
            .put("confirmed", h.getBoolean("confirmed", false)).put("error", h.getString("error", null))
    }
}
