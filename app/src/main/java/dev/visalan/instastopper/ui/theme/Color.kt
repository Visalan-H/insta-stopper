package dev.visalan.instastopper.ui.theme

import androidx.compose.ui.graphics.Color

/** Soft monochrome palette. No pure black, no pure white, no accent colours. */
object Palette {
    val Background = Color(0xFF121212)
    val Surface = Color(0xFF1C1C1C)
    val Outline = Color(0xFF2C2C2C)
    val TextPrimary = Color(0xFFE6E6E6)
    val TextSecondary = Color(0xFF9A9A9A)
    val TextDisabled = Color(0xFF5C5C5C)
}

/** Same values as [Palette] for plain Android views such as the block overlay. */
object PaletteInt {
    const val BACKGROUND = 0xFF121212.toInt()
    const val SURFACE = 0xFF1C1C1C.toInt()
    const val OUTLINE = 0xFF2C2C2C.toInt()
    const val TEXT_PRIMARY = 0xFFE6E6E6.toInt()
    const val TEXT_SECONDARY = 0xFF9A9A9A.toInt()
    const val TEXT_DISABLED = 0xFF5C5C5C.toInt()
    /** Background at about 96% opacity. */
    const val OVERLAY_BACKGROUND = 0xF5121212.toInt()
}
