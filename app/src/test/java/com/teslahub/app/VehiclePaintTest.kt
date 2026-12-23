package com.teslahub.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.DataInputStream

class VehiclePaintTest {
    @Test fun missingOrUnrecognisedPreferenceUsesStealthGrey() {
        assertEquals(VehiclePaint.STEALTH_GREY, VehiclePaint.fromKey(null))
        assertEquals(VehiclePaint.STEALTH_GREY, VehiclePaint.fromKey(""))
        assertEquals(VehiclePaint.STEALTH_GREY, VehiclePaint.fromKey("old_unknown_paint"))
    }

    @Test fun stablePaintKeysRoundTripWithoutUsingDisplayName() {
        val paints = VehiclePaint.entries
        assertEquals(7, paints.size)
        assertEquals(7, paints.map { it.key }.toSet().size)
        for (paint in paints) {
            assertEquals(paint, VehiclePaint.fromKey(paint.key))
        }
    }

    @Test fun legacySelectionAndModelChangesPreserveCompatiblePaint() {
        assertEquals(VehicleSelection(VehicleModel.MODEL_3, VehiclePaint.STEALTH_GREY), VehicleSelection.fromKeys(null, null))
        val legacy = VehicleSelection.fromKeys(null, "ultra_red")
        assertEquals(VehicleSelection(VehicleModel.MODEL_3, VehiclePaint.ULTRA_RED), legacy)
        assertEquals("vehicles/ultra_red.jpg", legacy.asset)
        assertEquals(VehicleSelection(VehicleModel.MODEL_Y, VehiclePaint.ULTRA_RED), legacy.withModel(VehicleModel.MODEL_Y))
        assertEquals(VehicleSelection(VehicleModel.MODEL_3, VehiclePaint.STEALTH_GREY),
            VehicleSelection(VehicleModel.MODEL_Y, VehiclePaint.COASTAL_BLUE).withModel(VehicleModel.MODEL_3))
        assertEquals(VehiclePaint.STEALTH_GREY, VehicleSelection.fromKeys("model_3", "coastal_blue").paint)
        assertEquals(VehiclePaint.STEALTH_GREY, VehicleSelection.fromKeys("model_y", "unknown").paint)
        assertEquals(6, VehicleModel.MODEL_3.paints.size)
        assertEquals(7, VehicleModel.MODEL_Y.paints.size)
    }

    @Test fun bundledRendersHaveJpegHeadersAndSameSize() {
        val assetRoot = File("src/main/assets")
        assertTrue("Vehicle image directory missing", assetRoot.isDirectory)
        val selections = VehicleModel.entries.flatMap { model -> model.paints.map { VehicleSelection(model, it) } }
        assertEquals(13, selections.map { it.asset }.toSet().size)
        val dimensions = selections.map { selection ->
            val file = File(assetRoot, selection.asset)
            assertTrue("Missing ${selection.asset}", file.isFile)
            assertTrue("Unexpectedly large image: ${file.length()}", file.length() in 1..150_000)
            jpegDimensions(file)
        }.toSet()
        assertEquals(1, dimensions.size)
        assertTrue(dimensions.single().first >= 600)
    }
    private fun jpegDimensions(file: File): Pair<Int, Int> {
        DataInputStream(file.inputStream().buffered()).use { input ->
            assertEquals(0xFFD8, input.readUnsignedShort())
            while (true) {
                assertEquals(0xFF, input.readUnsignedByte())
                var marker = input.readUnsignedByte()
                while (marker == 0xFF) marker = input.readUnsignedByte()
                val length = input.readUnsignedShort()
                if (marker in listOf(0xC0, 0xC1, 0xC2)) {
                    input.readUnsignedByte()
                    val height = input.readUnsignedShort()
                    val width = input.readUnsignedShort()
                    return width to height
                }
                check(marker != 0xDA && length >= 2) { "JPEG dimensions missing" }
                input.skipBytes(length - 2)
            }
        }
    }
}
