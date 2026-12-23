package com.teslahub.app

/** A successful command alone cannot claim a hotspot that was already on or unobservable. */
object DirectHotspotPolicy {
    fun ownedAfterConfirmation(enable: Boolean, automatic: Boolean, initiallyOn: Boolean?, previouslyOwned: Boolean) =
        enable && automatic && (previouslyOwned || initiallyOn == false)

    fun requiresUnlock(locked: Boolean, directReady: Boolean) = locked && !directReady

    fun restartAfterStop(automation: Boolean, feature: Boolean, connected: Boolean, suppressed: Boolean) =
        automation && feature && connected && !suppressed

    fun shutdownWakeMillis(remainingSeconds: Int?, owned: Boolean, stopOnDisconnect: Boolean, directReady: Boolean): Long? =
        if (remainingSeconds != null && owned && stopOnDisconnect && directReady)
            (remainingSeconds.coerceIn(0, 600) + 15L) * 1000 else null
}
