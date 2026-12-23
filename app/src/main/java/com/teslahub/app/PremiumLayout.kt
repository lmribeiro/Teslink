package com.teslahub.app

/** Small-screen and font-scale breakpoints; pure so they can be regression-tested without Android. */
internal data class PremiumLayout(val widthDp: Int, val fontScale: Float) {
    val inlineQuickActions get() = widthDp >= 350 && fontScale <= 1.15f
    val overlaidVehicle get() = inlineQuickActions
    val paintColumns get() = if (widthDp >= 380 && fontScale <= 1.3f) 6 else 3
    val modelYColorsPerRow get() = if (widthDp >= 430 && fontScale <= 1.3f) 7 else 4
}

/** Bluetooth names can include the model, which is already displayed under the name. */
internal fun vehicleDisplayName(savedName: String?): String {
    val name = savedName?.trim().orEmpty()
    if (name.isEmpty()) return "Your Tesla"
    val modelPrefix = VehicleModel.entries.map { "Tesla ${it.label} " }.firstOrNull { name.startsWith(it, ignoreCase = true) }
    val nickname = if (modelPrefix != null) name.drop(modelPrefix.length).trim() else name
    return nickname.ifEmpty { name }
}
