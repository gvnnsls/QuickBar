package dev.quickbar.search

import kotlin.math.roundToInt

internal data class PanelBounds(val width: Int, val height: Int, val y: Int)

// The visible frame starts below the status bar and ends at the keyboard.
// The panel reports heights in logical units at a fixed 390-unit viewport width.
internal fun fitPanel(
    screenWidth: Int, center: Int, available: Int, gap: Int,
    contentHeight: Int, fieldOffset: Int
): PanelBounds {
    // Leave one logical unit for rounding between the GL viewport and Android.
    val logicalHeight = contentHeight + 1
    val maxHeight = (available - 2 * gap).coerceAtLeast(1)
    val width = minOf((screenWidth * .92).roundToInt(),
        (maxHeight * 390 / logicalHeight).coerceAtLeast(1))
    val height = (logicalHeight * width / 390f).roundToInt()
    val desired = center - (fieldOffset * width / 390f).roundToInt()
    val y = desired.coerceIn(0, (available - gap - height).coerceAtLeast(0))
    return PanelBounds(width, height, y)
}
