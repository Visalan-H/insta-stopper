package dev.visalan.instastopper.ui.theme

import androidx.compose.ui.graphics.Color

/** Soft monochrome palette. No pure black, no pure white, no accent colours. */
object Palette {
    val Background = Color(0xFF121212)
    val Surface = Color(0xFF262626)
    val Outline = Color(0xFF444444)
    val TextPrimary = Color(0xFFEDEDED)
    val TextSecondary = Color(0xFFB8B8B8)
    val TextDisabled = Color(0xFF777777)
}

/** Same values as [Palette] for plain Android views such as the block overlay. */
object PaletteInt {
    const val BACKGROUND = 0xFF121212.toInt()
    const val SURFACE = 0xFF262626.toInt()
    const val OUTLINE = 0xFF444444.toInt()
    const val TEXT_PRIMARY = 0xFFEDEDED.toInt()
    const val TEXT_SECONDARY = 0xFFB8B8B8.toInt()
    const val TEXT_DISABLED = 0xFF777777.toInt()
    /** Background at about 96% opacity. */
    const val OVERLAY_BACKGROUND = 0xF5121212.toInt()
}
