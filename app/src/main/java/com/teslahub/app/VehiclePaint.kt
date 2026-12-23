package com.teslahub.app

/** Stable keys are independent of labels so existing installations survive future copy changes. */
enum class VehiclePaint(val key: String, val label: String, val swatch: Int) {
    STEALTH_GREY("stealth_grey", "Stealth Grey", 0xFF515157.toInt()),
    PEARL_WHITE("pearl_white", "Pearl White Multi-Coat", 0xFFF0F0EE.toInt()),
    DIAMOND_BLACK("diamond_black", "Diamond Black", 0xFF151517.toInt()),
    COASTAL_BLUE("coastal_blue", "Coastal Blue", 0xFF5C788C.toInt()),
    MARINE_BLUE("marine_blue", "Marine Blue", 0xFF1F3D68.toInt()),
    QUICKSILVER("quicksilver", "Quicksilver", 0xFFB6BAC1.toInt()),
    ULTRA_RED("ultra_red", "Ultra Red", 0xFFA9081B.toInt());

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: STEALTH_GREY
    }
}

/** Local render catalogue, independent of the paired vehicle. */
enum class VehicleModel(val key: String, val label: String) {
    MODEL_3("model_3", "Model 3"),
    MODEL_Y("model_y", "Model Y");

    val paints: List<VehiclePaint> get() = VehiclePaint.entries.filter { this == MODEL_Y || it != VehiclePaint.COASTAL_BLUE }

    fun compatiblePaint(paint: VehiclePaint): VehiclePaint = paint.takeIf { it in paints } ?: VehiclePaint.STEALTH_GREY

    fun asset(paint: VehiclePaint): String {
        require(paint in paints)
        return if (this == MODEL_3) "vehicles/${paint.key}.jpg" else "vehicles/$key/${paint.key}.jpg"
    }

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: MODEL_3
    }
}

data class VehicleSelection(val model: VehicleModel, val paint: VehiclePaint) {
    init { require(paint in model.paints) }
    val asset get() = model.asset(paint)
    fun withModel(value: VehicleModel) = VehicleSelection(value, value.compatiblePaint(paint))

    companion object {
        fun fromKeys(modelKey: String?, paintKey: String?): VehicleSelection {
            val model = VehicleModel.fromKey(modelKey)
            return VehicleSelection(model, model.compatiblePaint(VehiclePaint.fromKey(paintKey)))
        }
    }
}
