package me.haroldmartin.riso.showcase

import androidx.compose.ui.graphics.Color
import me.haroldmartin.riso.RisoPaletteColor

@Suppress("MagicNumber")
internal enum class AccentTrialColor(
    val label: String,
    val todosLight: Color,
    val stockMatch: RisoPaletteColor,
    val candidate: Color,
) {
    Red("Red", Color(0xFFFF3B30), RisoPaletteColor.Red, Color(0xFFFF0033)),
    Orange("Orange", Color(0xFFFF9500), RisoPaletteColor.Red, Color(0xFFFF9900)),
    Yellow("Yellow", Color(0xFFFFCC00), RisoPaletteColor.Yellow, Color(0xFFEEBB00)),
    Green("Green", Color(0xFF19C759), RisoPaletteColor.Green, Color(0xFF009900)),
    LightBlue("Light blue", Color(0xFF51AAF2), RisoPaletteColor.Cyan, Color(0xFF88CCFF)),
    Blue("Blue", Color(0xFF007AFF), RisoPaletteColor.Cyan, Color(0xFF0088DD)),
    Indigo("Indigo", Color(0xFF5856D6), RisoPaletteColor.Purple, Color(0xFF6655FF)),
    Purple("Purple", Color(0xFFC077DB), RisoPaletteColor.Pink, Color(0xFFAA00FF)),
    Pink("Pink", Color(0xFFEA426A), RisoPaletteColor.Red, Color(0xFFFF77CC)),
    Rose("Rose", Color(0xFFD9A69F), RisoPaletteColor.Red, Color(0xFFFFBBBB)),
    Brown("Brown", Color(0xFF9D8563), RisoPaletteColor.BlueGray, Color(0xFF995511)),
    Gray("Gray", Color(0xFF5B6770), RisoPaletteColor.BlueGray, Color(0xFF888888)),
}
