package com.teslahub.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

internal enum class HeadunitAction { SESSION, TESLA, UNLOCK, STOP }

/** Only the qualified Android Auto Settings page and its exact server menu commands. */
internal class HeadunitSettingsTask(private val service: HotspotAccessibilityService) {
    private data class Request(val action: HeadunitAction, val done: (String?) -> Unit,
        val transaction: HeadunitMenuTransaction = HeadunitMenuTransaction(action != HeadunitAction.STOP),
        val deadline: Long = SystemClock.elapsedRealtime() + 20_000,
        var menuOpened: Boolean = false, var menuClosedAfterClick: Boolean = false,
        var confirmationOpened: Boolean = false, var cancelled: Boolean = false, var dismissing: Boolean = false) {
        val on get() = action != HeadunitAction.STOP
    }
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Request? = null
    val busy get() = pending != null
    private val tick = object : Runnable {
        override fun run() {
            advance()
            if (pending?.dismissing == false) handler.postDelayed(this, 250)
        }
    }
    fun request(action: HeadunitAction, done: (String?) -> Unit) {
        if (busy) { done("Android Auto settings action already in progress"); return }
        val request = Request(action, done)
        pending = request
        HeadunitServerController.detail = if (request.on) "Starting headunit server…" else "Stopping headunit server…"
        DriveEvents.changed(service)
        try { service.startActivity(Intent(Intent.ACTION_APPLICATION_PREFERENCES)
            .setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { finish("Open Android Auto settings to change its headunit server"); return }
        handler.postDelayed(tick, 300)
    }
    fun cancelStart() {
        val r = pending ?: return
        if (!r.on) return
        r.cancelled = true
        if (!r.transaction.clicked) finish("Headunit server start cancelled")
        // A command already accepted is observed once, then the controller cleans it up.
    }
    fun disconnect() { finish("Drive assistance disconnected; check Android Auto's server manually", false) }
    fun advance() {
        val r = pending ?: return
        if (r.dismissing) return
        val prefs = HubPreferences(service)
        if (!prefs.headunitAssistanceApproved) { finish("Android Auto settings assistance is disabled"); return }
        if (service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) { finish("Unlock the phone to change the headunit server"); return }
        if (r.action == HeadunitAction.UNLOCK && !prefs.startHeadunitOnUnlock) {
            finish("Headunit server start on unlock disabled", false); return
        }
        if (r.action == HeadunitAction.TESLA && (!prefs.automationEnabled || !prefs.autoTeslaAndroidAutoEnabled || !HubRuntime.carConnected)) {
            r.cancelled = true
            if (!r.transaction.clicked) { finish("Headunit server start cancelled"); return }
        }
        if (SystemClock.elapsedRealtime() >= r.deadline) {
            finish("Headunit server not confirmed; check Android Auto's developer menu"); return
        }
        val root = service.rootInActiveWindow ?: return
        if (root.packageName?.toString() != PACKAGE) return
        val starts = exactText(root, START)
        val stops = exactText(root, STOP)
        val menuPresent = starts.isNotEmpty() || stops.isNotEmpty()
        if (menuPresent && r.menuOpened) {
            if (starts.size > 1 || stops.size > 1) { finish("Android Auto server menu is ambiguous"); return }
            val decision = r.transaction.observe(starts.isNotEmpty(), stops.isNotEmpty(), r.confirmationOpened)
            when (decision) {
                HeadunitMenuTransaction.Decision.INVALID -> finish("Android Auto server menu is not recognized")
                HeadunitMenuTransaction.Decision.WAIT -> Unit
                HeadunitMenuTransaction.Decision.COMPLETE -> {
                    if (!r.on) { prefs.headunitServerOwned = false; prefs.headunitServerAutomatic = false }
                    android.util.Log.i("TeslaHubHeadunit", "Menu confirmed server ${if (r.on) "on" else "off"}; owned=${prefs.headunitServerOwned}")
                    if (r.action == HeadunitAction.UNLOCK) {
                        dismissConfirmedMenu(r)
                        return
                    }
                    finish(if (r.cancelled) "Headunit server start cancelled" else null)
                }
                HeadunitMenuTransaction.Decision.CLICK_ONCE -> {
                    val command = if (r.on) starts.single() else stops.single()
                    if (clickableParent(command)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) {
                        finish("Android Auto server command was not accepted"); return
                    }
                    android.util.Log.i("TeslaHubHeadunit", "Accepted ${if (r.on) "start" else "stop"} menu command")
                    // Retain cleanup responsibility even if interruption prevents confirmation.
                    if (r.transaction.startedByThisRequest) {
                        prefs.headunitServerOwned = true; prefs.headunitServerAutomatic = r.action == HeadunitAction.TESLA
                    }
                }
            }
            return
        }
        // Never navigate any Android Auto page other than its settings landing page.
        if (exactText(root, PAGE_MARKERS).size < 2) return
        if (r.transaction.clicked) r.menuClosedAfterClick = true
        if (!r.menuOpened || r.menuClosedAfterClick && !r.confirmationOpened) {
            val buttons = nodes(root).filter { it.contentDescription?.toString() in MORE }
            val button = buttons.singleOrNull() ?: return
            if (clickableParent(button)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) {
                finish("Android Auto settings menu could not be opened"); return
            }
            if (r.menuOpened) r.confirmationOpened = true
            r.menuOpened = true
        }
    }
    // Close only the verified menu. On the landing page use its own navigation button.
    private fun dismissConfirmedMenu(r: Request) {
        r.dismissing = true
        val menu = service.rootInActiveWindow
        if (menu?.packageName?.toString() != PACKAGE || exactText(menu, STOP).size != 1 ||
            !service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
            finish(null); return
        }
        handler.removeCallbacks(tick)
        handler.postDelayed({
            if (pending !== r) return@postDelayed
            val page = service.rootInActiveWindow
            if (!PhoneUnlockMonitor.locked(service) && HubPreferences(service).startHeadunitOnUnlock &&
                page?.packageName?.toString() == PACKAGE && exactText(page, PAGE_MARKERS).size >= 2) {
                nodes(page).singleOrNull { it.contentDescription?.toString() in UP && it.isClickable && it.isEnabled }
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            finish(null)
        }, 350)
    }
    private fun finish(error: String?, returnToHub: Boolean = true) {
        val r = pending ?: return
        pending = null; handler.removeCallbacksAndMessages(null)
        HeadunitServerController.detail = error ?: if (r.on) {
            if (HubPreferences(service).startHeadunitOnUnlock) "Headunit server on · ready between trips"
            else if (HubPreferences(service).headunitServerOwned) "Headunit server on · managed for this session"
            else "Headunit server was already on · kept under your control"
        } else "Headunit server off"
        if (error != null) android.util.Log.w("TeslaHubHeadunit", error)
        if (returnToHub && r.action != HeadunitAction.UNLOCK) try {
            service.startActivity(Intent(service, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        } catch (_: Exception) { }
        r.done(error); DriveEvents.changed(service); DriveEvents.engineChanged(service)
    }
    private fun nodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>(); val todo = java.util.ArrayDeque<AccessibilityNodeInfo>()
        todo.add(root)
        while (todo.isNotEmpty() && result.size < 400) {
            val node = todo.removeFirst(); result.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let(todo::addLast)
        }
        return result
    }
    private fun exactText(root: AccessibilityNodeInfo, labels: Set<String>) = nodes(root).filter { it.text?.toString() in labels }
    private fun clickableParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        repeat(5) { val n = current ?: return null
            if (n.isClickable && n.isEnabled) return n
            current = n.parent
        }
        return null
    }
    companion object {
        const val PACKAGE = "com.google.android.projection.gearhead"
        private val START = setOf("Iniciar serv. unid. principal", "Iniciar serv. unidade principal", "Iniciar servidor da unidade principal", "Start headunit server", "Start head unit server")
        private val STOP = setOf("Parar serv. unidade principal", "Parar servidor da unidade principal", "Stop headunit server", "Stop head unit server")
        private val MORE = setOf("Mais opções", "More options")
        private val UP = setOf("Navegar para cima", "Navigate up")
        private val PAGE_MARKERS = setOf("Associar veículo", "Ajuda para estabelecer ligação", "Inicie o Android Auto automaticamente", "Personalize o Launcher",
            "Connect a car", "Connection help", "Start Android Auto automatically", "Customize launcher")
    }
}
