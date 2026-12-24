package com.teslahub.app

internal object LockedHotspotPolicy {
    fun labelMatches(description: String?) = description == "PA Móvel"

    fun allowStart(automatic: Boolean, automationEnabled: Boolean, hotspotEnabled: Boolean,
        connected: Boolean, suppressed: Boolean) = if (automatic)
        automationEnabled && hotspotEnabled && connected && !suppressed
    else !connected

    fun allowStop(automatic: Boolean, owned: Boolean, stopOnDisconnect: Boolean,
        connected: Boolean, tripActive: Boolean) =
        !connected && !tripActive && (!automatic || owned && stopOnDisconnect)

    // HyperOS exposes some switches without a checked state. Tethering is verified separately.
    fun tileMatchesSource(enable: Boolean, checkable: Boolean, checked: Boolean) =
        if (enable) !checked else !checkable || checked

    enum class PanelAction { DISMISS, BACK, FINISH }

    fun panelAction(attempts: Int, locked: Boolean, sameWindow: Boolean, shortcutVisible: Boolean): PanelAction {
        if (!locked || !sameWindow || !shortcutVisible) return PanelAction.FINISH
        return when (attempts) {
            0 -> PanelAction.DISMISS
            1 -> PanelAction.BACK
            else -> PanelAction.FINISH
        }
    }
}

internal object XiaomiHotspotPage {
    const val PACKAGE = "com.android.settings"
    const val SWITCH = "android:id/checkbox"
    private const val MAIN = "Ponto de Acesso Móvel"
    private const val SETUP = "Configurar Ponto de Acesso Móvel"

    fun mainRow(titles: List<String?>): Int? {
        if (titles.count { it == SETUP } != 1) return null
        return titles.indices.singleOrNull { titles[it] == MAIN }
    }
}

/** An OEM may deliver several stale switch events after one click. Never click twice. */
class HotspotSwitchTransaction(val desiredOn: Boolean) {
    enum class Decision { COMPLETE, CLICK_ONCE, WAIT }
    var initiallyOn: Boolean? = null
        private set
    var clicked: Boolean = false
        private set
    val startedByThisRequest: Boolean get() = desiredOn && initiallyOn == false && clicked
    fun observe(on: Boolean): Decision {
        if (initiallyOn == null) initiallyOn = on
        if (on == desiredOn) return Decision.COMPLETE
        if (clicked) return Decision.WAIT
        clicked = true
        return Decision.CLICK_ONCE
    }
}
