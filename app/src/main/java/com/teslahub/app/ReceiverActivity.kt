package com.teslahub.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ClipDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import org.json.JSONObject

/** All troubleshooting actions use the existing controllers and permission flows. */
class ReceiverActivity : Activity() {
    private enum class Page(val title: String) {
        OVERVIEW("Diagnostics"), REPORT("Diagnostic report"), ASSISTANCE("Drive assistance"),
        RECOVERY("Force-stop recovery"), ANDROID_AUTO("Android Auto"), AUDIO("Tesla Bluetooth audio"),
        BATTERY("Battery & background"), SOURCE("Open source")
    }

    private lateinit var shell: PremiumUi.Shell
    private lateinit var page: Page
    private var diagnostics = false
    private var serverToggle: Switch? = null
    private var unlockToggle: Switch? = null
    private var receiverStatus: TextView? = null
    private var assistanceStatus: TextView? = null
    private var recoveryStatus: TextView? = null
    private var recoveryButton: Button? = null
    private var updating = false
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            refreshVisibleStatus()
            if (page in listOf(Page.ANDROID_AUTO, Page.ASSISTANCE, Page.RECOVERY))
                handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DriveUi.installTheme(this)
        super.onCreate(savedInstanceState)
        diagnostics = intent.getBooleanExtra("diagnostics_tab", false)
        shell = PremiumUi.shell(this) { tab ->
            if (diagnostics && tab == PremiumUi.Tab.DIAGNOSTICS) show(Page.OVERVIEW)
            else PremiumUi.goToMain(this, tab)
        }
        val initial = savedInstanceState?.getString("page")?.let { runCatching { Page.valueOf(it) }.getOrNull() }
        show(initial ?: if (diagnostics) Page.OVERVIEW else Page.ANDROID_AUTO)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", page.name)
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        if (diagnostics && page != Page.OVERVIEW) show(Page.OVERVIEW) else super.onBackPressed()
    }

    private fun show(next: Page) {
        page = next
        handler.removeCallbacks(refresh)
        serverToggle = null; unlockToggle = null; receiverStatus = null; assistanceStatus = null
        recoveryStatus = null; recoveryButton = null
        val tab = if (diagnostics) PremiumUi.Tab.DIAGNOSTICS else PremiumUi.Tab.SETTINGS
        if (next == Page.REPORT) {
            shell.showFixed(reportViewer(), tab)
            return
        }
        val root = PremiumUi.page(this)
        PremiumUi.title(this, root, if (!diagnostics && next == Page.ANDROID_AUTO) "Android Auto setup" else next.title,
            if (next == Page.OVERVIEW) null else ({ onBackPressed() }))
        when (next) {
            Page.OVERVIEW -> overview(root)
            Page.ASSISTANCE -> assistance(root)
            Page.RECOVERY -> recovery(root)
            Page.ANDROID_AUTO -> androidAuto(root)
            Page.AUDIO -> audio(root)
            Page.BATTERY -> battery(root)
            Page.SOURCE -> source(root)
            Page.REPORT -> Unit
        }
        shell.show(root, tab)
        handler.post(refresh)
    }

    private fun overview(root: LinearLayout) {
        val p = DriveUi.colors(this)
        val reportCard = DriveUi.card(this, root)
        val row = DriveUi.row(this)
        val wide = resources.configuration.screenWidthDp >= 365 && resources.configuration.fontScale <= 1.2f
        val art = PremiumUi.icon(this, "terminal")
        if (wide) {
            row.addView(art, LinearLayout.LayoutParams(DriveUi.dp(this, 43), DriveUi.dp(this, 43)).apply { marginEnd = DriveUi.dp(this@ReceiverActivity, 14) })
            row.addView(View(this).apply { setBackgroundColor(p.border) }, LinearLayout.LayoutParams(DriveUi.dp(this, 1), DriveUi.dp(this, 66)).apply { marginEnd = DriveUi.dp(this@ReceiverActivity, 12) })
        }
        val labels = DriveUi.column(this)
        val heading = DriveUi.row(this)
        if (!wide) heading.addView(art, LinearLayout.LayoutParams(DriveUi.dp(this, 27), DriveUi.dp(this, 27)).apply { marginEnd = DriveUi.dp(this@ReceiverActivity, 9) })
        heading.addView(DriveUi.text(this, "Diagnostic report", 18f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        labels.addView(heading)
        labels.addView(DriveUi.text(this, "Service status, logs and technical details", 12.5f, p.muted))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        reportCard.addView(row)
        DriveUi.gap(this, if (wide) labels else reportCard, 6)
        val actions = DriveUi.row(this)
        val view = DriveUi.button(this, "View report", true) { show(Page.REPORT) }
        val copy = DriveUi.button(this, "Copy report") { copyReport(reportText()) }
        DriveUi.buttonStyle(view, true, true); DriveUi.buttonStyle(copy, false, true)
        actions.addView(view, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = DriveUi.dp(this@ReceiverActivity, 4) })
        actions.addView(copy, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = DriveUi.dp(this@ReceiverActivity, 4) })
        (if (wide) labels else reportCard).addView(actions, LinearLayout.LayoutParams(-1, -2))
        (reportCard.layoutParams as LinearLayout.LayoutParams).bottomMargin = DriveUi.dp(this, 16)

        fun group(title: String): LinearLayout = PremiumUi.compactCard(this, root).apply {
            addView(DriveUi.text(this@ReceiverActivity, title, 19f, bold = true).apply {
                setPadding(DriveUi.dp(this@ReceiverActivity, 6), DriveUi.dp(this@ReceiverActivity, 9), 0, DriveUi.dp(this@ReceiverActivity, 8))
            })
        }
        val troubleshooting = group("Troubleshooting")
        PremiumUi.navigationRow(this, troubleshooting, "Drive assistance", "Permissions and setup", "car") { show(Page.ASSISTANCE) }
        PremiumUi.navigationRow(this, troubleshooting, "Force-stop recovery", "Restore background services", "refresh") { show(Page.RECOVERY) }
        PremiumUi.navigationRow(this, troubleshooting, "Android Auto", "Receiver and server diagnostics", "navigation") { show(Page.ANDROID_AUTO) }
        PremiumUi.navigationRow(this, troubleshooting, "Tesla Bluetooth audio", "Audio connection settings", "bluetooth") { show(Page.AUDIO) }
        PremiumUi.navigationRow(this, troubleshooting, "Battery & background", "Battery optimisation and permissions", "battery") { show(Page.BATTERY) }
        val information = group("Information")
        PremiumUi.navigationRow(this, information, "Open source", "Licences and source code", "code") { show(Page.SOURCE) }
    }

    private fun reportText() = DiagnosticRedaction.report(report())

    private fun copyReport(text: String) {
        val clip = ClipData.newPlainText("Teslink diagnostics", text)
        if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(this, "Diagnostic report copied", Toast.LENGTH_SHORT).show()
    }

    private fun reportViewer(): LinearLayout {
        val root = PremiumUi.page(this)
        val p = DriveUi.colors(this)
        PremiumUi.title(this, root, Page.REPORT.title) { onBackPressed() }
        var snapshot = reportText()
        val search = EditText(this).apply { hint = "Search report"; setSingleLine(true); textSize = 14f }
        val tools = DriveUi.row(this)
        tools.addView(search, LinearLayout.LayoutParams(0, -2, 1f))
        val next = DriveUi.button(this, "Next") { }
        tools.addView(next, LinearLayout.LayoutParams(-2, -2))
        root.addView(tools)
        val actions = DriveUi.row(this)
        val copy = DriveUi.button(this, "Copy report", true) { copyReport(snapshot) }
        val refresh = DriveUi.button(this, "Refresh") { }
        actions.addView(copy, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = DriveUi.dp(this@ReceiverActivity, 4) })
        actions.addView(refresh, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = DriveUi.dp(this@ReceiverActivity, 4) })
        root.addView(actions)
        DriveUi.gap(this, root, 6)
        val text = DriveUi.text(this, snapshot, 12f, p.text).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(DriveUi.dp(this@ReceiverActivity, 10), DriveUi.dp(this@ReceiverActivity, 10), DriveUi.dp(this@ReceiverActivity, 10), DriveUi.dp(this@ReceiverActivity, 10))
        }
        val scroll = ScrollView(this).apply {
            background = DriveUi.round(this@ReceiverActivity, p.card, border = p.border)
            addView(text, FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        var match = -1
        fun find(advance: Boolean) {
            val query = search.text.toString()
            if (query.isBlank()) {
                text.text = snapshot; match = -1; search.error = null; next.isEnabled = false
                return
            }
            val start = if (advance && match >= 0) match + query.length else 0
            match = snapshot.indexOf(query, start, ignoreCase = true).takeIf { it >= 0 } ?: snapshot.indexOf(query, ignoreCase = true)
            next.isEnabled = match >= 0
            if (match < 0) { text.text = snapshot; search.error = "No matches"; return }
            search.error = null
            val colored = SpannableString(snapshot)
            colored.setSpan(BackgroundColorSpan(p.warning), match, match + query.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            colored.setSpan(ForegroundColorSpan(Color.BLACK), match, match + query.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.text = colored
            val offset = match
            scroll.post { text.layout?.let { layout -> scroll.smoothScrollTo(0, layout.getLineTop(layout.getLineForOffset(offset))) } }
        }
        next.isEnabled = false
        next.setOnClickListener { find(true) }
        search.doAfterTextChanged { find(false) }
        refresh.setOnClickListener { snapshot = reportText(); find(false) }
        return root
    }

    private fun assistance(root: LinearLayout) {
        val p = DriveUi.colors(this)
        val card = DriveUi.card(this, root)
        card.addView(DriveUi.text(this, "Android can disable or disconnect Accessibility access independently of your Teslink preferences. Restore it here if either managed action is blocked. Manual Android Auto and phone hotspot settings remain available.", 14f, p.muted))
        DriveUi.gap(this, card, 12)
        assistanceStatus = DriveUi.text(this, "", 13f, p.muted).also { card.addView(it) }
        DriveUi.gap(this, card, 8)
        card.addView(DriveUi.button(this, "Restore Drive assistance") { DriveAssistance.repair(this) })
    }

    private fun recovery(root: LinearLayout) {
        val p = DriveUi.colors(this)
        val card = DriveUi.card(this, root)
        card.addView(DriveUi.text(this, "Optional USB setup lets Teslink restore its own previously approved Drive assistance when you reopen it after a force-stop. Recovery stays off until you enable it. Android's live service connection still determines readiness.", 14f, p.muted))
        DriveUi.gap(this, card, 12)
        recoveryStatus = DriveUi.text(this, "", 14f, p.muted).also { card.addView(it) }
        recoveryButton = DriveUi.button(this, "Enable recovery") { ForceStopRecovery.configure(this) { refreshVisibleStatus() } }.also { card.addView(it) }
        DriveUi.gap(this, card, 8)
        card.addView(DriveUi.button(this, "USB permission setup & removal") { ForceStopRecovery.usbSetup(this) })
    }

    private fun androidAuto(root: LinearLayout) {
        val p = DriveUi.colors(this)
        val live = DriveUi.card(this, root)
        live.addView(DriveUi.text(this, "Receiver status", 18f, bold = true))
        receiverStatus = DriveUi.text(this, "", 14f, p.muted).also { live.addView(it) }
        DriveUi.setting(this, live, "Phone receiver controls", "Start, stop and display preferences") { controls("phone") }
        DriveUi.setting(this, live, "Tesla projection controls", "Start, stop and browser status") { controls("tesla") }
        val aa = DriveUi.card(this, root)
        aa.addView(DriveUi.text(this, "Receiver setup", 18f, bold = true))
        aa.addView(DriveUi.text(this, "1. Read the receiver notice.\n2. Enable server assistance below, or start the server manually in Android Auto settings.\n3. In Teslink, start Phone Mode or Tesla projection. Tesla projection uses the separate Teslink Receiver APK. Start the developer headunit server before locking the phone.", 14f, p.muted))
        DriveUi.gap(this, aa, 12)
        aa.addView(DriveUi.button(this, "Read receiver notice") { AndroidAutoController.openReceiverSetup(this) })
        DriveUi.gap(this, aa, 8)
        aa.addView(DriveUi.button(this, "Android Auto settings") { AndroidAutoController.openAndroidAutoSettings(this) })
        DriveUi.gap(this, aa, 12)
        aa.addView(DriveUi.text(this, "Android Auto 17.4 and newer require the headunit server. Enable developer mode in Android Auto and allow Drive assistance to manage the server while your phone is unlocked.", 13f, p.muted))
        DriveUi.gap(this, aa, 12)
        val row = DriveUi.row(this)
        row.addView(DriveUi.text(this, "Manage headunit server", 16f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        val prefs = HubPreferences(this)
        val toggle = DriveUi.toggle(this, "Manage Android Auto headunit server", prefs.manageHeadunitServer) { checked ->
            if (!updating) {
                if (checked) HeadunitServerController.setup(this) { refreshVisibleStatus() }
                else {
                    prefs.manageHeadunitServer = false
                    AndroidAutoController.retryServerCleanup(this)
                }
                refreshVisibleStatus()
                DriveEvents.changed(this)
            }
        }
        serverToggle = toggle
        row.addView(toggle); aa.addView(row)
        aa.addView(DriveUi.text(this, "Teslink starts the server for each session and leaves manually started servers alone. Stop projection before changing these options.", 13f, p.muted))
        DriveUi.gap(this, aa, 12)
        val unlockRow = DriveUi.row(this)
        unlockRow.addView(DriveUi.text(this, "Start server on unlock", 16f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        val unlock = DriveUi.toggle(this, "Start Android Auto server on unlock", prefs.startHeadunitOnUnlock) { checked ->
            if (!updating) {
                prefs.startHeadunitOnUnlock = checked
                if (!checked) AndroidAutoController.retryServerCleanup(this)
                DriveEvents.changed(this)
            }
        }
        unlockToggle = unlock
        unlockRow.addView(unlock); aa.addView(unlockRow)
        aa.addView(DriveUi.text(this, "After each unlock, Teslink briefly opens Android Auto settings if the server is off. It keeps the server on between trips, even without a Bluetooth connection.", 13f, p.muted))
        DriveUi.gap(this, aa, 8)
        aa.addView(DriveUi.button(this, "Set up server assistance") { HeadunitServerController.setup(this) })
        DriveUi.gap(this, aa, 8)
        aa.addView(DriveUi.button(this, "Manual server options") { DriveAssistance.manualServer(this) })
    }

    private fun controls(detail: String) {
        startActivity(Intent(this, MainActivity::class.java).putExtra("screen_detail", detail)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    private fun audio(root: LinearLayout) {
        val card = DriveUi.card(this, root)
        card.addView(DriveUi.text(this, "Pair the phone with the Tesla and enable Media audio and Phone calls for that pairing. Choose Bluetooth as the audio source in the Tesla. Tesla Mode leaves audio and microphone routing to Android.", 14f, DriveUi.colors(this).muted))
        DriveUi.gap(this, card, 12)
        card.addView(DriveUi.button(this, "Bluetooth settings") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) })
    }

    private fun battery(root: LinearLayout) {
        val card = DriveUi.card(this, root)
        card.addView(DriveUi.text(this, "Teslink's connection monitor waits for Bluetooth events without holding a wake lock in standby. On ColorOS, allow background activity for Teslink and Teslink Receiver. Internet sharing, navigation and active projection affect battery use.", 14f, DriveUi.colors(this).muted))
        DriveUi.gap(this, card, 12)
        card.addView(DriveUi.button(this, "App battery & permissions") { appPermissions(packageName) })
        if (TeslaReceiverClient.compatibleReceiver(this)) {
            DriveUi.gap(this, card, 8)
            card.addView(DriveUi.button(this, "Receiver battery & permissions") { appPermissions(ReceiverBridge.RECEIVER) })
        }
    }

    private fun appPermissions(id: String) {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$id")))
    }

    private fun source(root: LinearLayout) {
        val p = DriveUi.colors(this)
        val card = DriveUi.card(this, root)
        card.addView(DriveUi.text(this, "Teslink includes a modified Open Headunit receiver. The combined source follows AGPL-3.0-or-later. Source, pinned receiver revision, patches and notices are available in the project.", 14f, p.muted))
        DriveUi.gap(this, card, 12)
        card.addView(DriveUi.button(this, "Read AGPL license") {
            val content = assets.open("notices/AGPL-3.0.txt").bufferedReader().use { it.readText() } + "\n\n" +
                assets.open("notices/COPYRIGHT_MICHAEL_REID_GPLv3AFFERO.txt").bufferedReader().use { it.readText() }
            val text = DriveUi.text(this, content, 13f).apply {
                setPadding(DriveUi.dp(this@ReceiverActivity, 16), DriveUi.dp(this@ReceiverActivity, 12), DriveUi.dp(this@ReceiverActivity, 16), DriveUi.dp(this@ReceiverActivity, 12))
                setTextIsSelectable(true)
            }
            AlertDialog.Builder(this).setTitle("AGPL-3.0-or-later").setView(ScrollView(this).apply { addView(text) })
                .setPositiveButton("Close", null).show()
        })
        DriveUi.gap(this, card, 8)
        card.addView(DriveUi.button(this, "Source & licenses") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lmribeiro/Teslink/releases/tag/v${AppInfo.version(this)}")))
        })
        card.addView(DriveUi.text(this, "Teslink ${AppInfo.version(this)}", 12f, p.muted))
    }

    private fun refreshVisibleStatus() {
        assistanceStatus?.text = DiagnosticRedaction.report(DriveAssistance.snapshot(this))
        recoveryStatus?.text = ForceStopRecovery.status(this)
        recoveryButton?.text = if (ForceStopRecovery.enabled(this)) "Disable recovery" else "Enable recovery"
        receiverStatus?.text = "${AndroidAutoController.label()}\n${AndroidAutoController.teslaLabel()}\nBrowser server: ${HubRuntime.serverError}"
        serverToggle?.let { toggle ->
            val prefs = HubPreferences(this)
            updating = true
            toggle.isChecked = prefs.manageHeadunitServer
            toggle.isEnabled = !AndroidAutoController.phoneActive() && !AndroidAutoController.teslaActive() && !HotspotController.busy
            unlockToggle?.isChecked = prefs.startHeadunitOnUnlock
            unlockToggle?.isEnabled = toggle.isEnabled && prefs.manageHeadunitServer && prefs.headunitAssistanceApproved
            updating = false
        }
    }

    private fun report(): JSONObject {
        val prefs = HubPreferences(this)
        return JSONObject().put("appVersion", AppInfo.version(this)).put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android", Build.VERSION.RELEASE).put("automatic", prefs.automationEnabled)
            .put("autoTeslaAndroidAutoEnabled", prefs.autoTeslaAndroidAutoEnabled).put("autoHotspotEnabled", prefs.autoHotspotEnabled)
            .put("companionApproved", PhoneAutoLaunch.associated(this)).put("carConnected", HubRuntime.carConnected)
            .put("monitorRunning", HubRuntime.automationMonitorRunning).put("idlePolling", false)
            .put("waitingForUnlock", HubRuntime.waitingForUnlock).put("phoneUnlock", PhoneUnlockMonitor.snapshot(this))
            .put("disconnectSeconds", prefs.graceSeconds).put("hotspot", HotspotAssistance.state(this).label).put("hotspotAction", HubRuntime.hotspotDetail)
            .put("hotspotAssistanceEnabled", HotspotController.available(this)).put("automaticHotspotOwned", prefs.automaticHotspotOwned)
            .put("hotspotServiceConnected", HotspotController.service != null)
            .put("directHotspot", DirectHotspot.snapshot(this))
            .put("driveAssistance", DriveAssistance.snapshot(this))
            .put("forceStopRecovery", ForceStopRecovery.snapshot(this))
            .put("headunitServer", HeadunitServerController.snapshot(this))
            .put("lastError", HubRuntime.automationLastError ?: JSONObject.NULL)
            .put("localRoute", HubRuntime.localRouteStatus).put("browserConnected", HubRuntime.browserConnected())
            .put("teslaReceiver", TeslaReceiverClient.diagnostics())
            .put("recentBrowserProjection", BrowserProjectionEvidence.snapshot(this))
            .put("browserServer", HubRuntime.serverError).put("receiver", AndroidAutoController.stateJson())
    }
    override fun onStart() { super.onStart(); handler.removeCallbacks(refresh); handler.post(refresh) }
    override fun onStop() { handler.removeCallbacks(refresh); super.onStop() }
}
