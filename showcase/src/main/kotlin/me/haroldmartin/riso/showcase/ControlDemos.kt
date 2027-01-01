package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoHoldButton
import me.haroldmartin.riso.RisoIconLabel
import me.haroldmartin.riso.RisoNumberEntry
import me.haroldmartin.riso.RisoRoundToggleButton
import me.haroldmartin.riso.RisoTextAutoSize
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoWindowColors
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private val MAX_PERCENT = BigDecimal.TEN * BigDecimal.TEN

@Composable
internal fun ColumnScope.RoundToggleDemo() {
    val locale = LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    var selected by rememberSaveable { mutableStateOf(listOf(first)) }
    Text("Repeat on these days")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        DayOfWeek.entries.indices.forEach { offset ->
            val day = first + offset.toLong()
            RisoRoundToggleButton(
                checked = day in selected,
                contentDescription = day.getDisplayName(TextStyle.FULL_STANDALONE, locale),
                onCheckedChange = { checked -> selected = if (checked) selected + day else selected - day },
            ) { Text(day.getDisplayName(TextStyle.NARROW_STANDALONE, locale)) }
        }
    }
}

@Composable
internal fun HoldDemo() {
    var count by rememberSaveable { mutableIntStateOf(0) }
    Text("Completed holds: $count")
    RisoHoldButton(label = "Hold to stop", onClick = { count++ })
}

@Composable
internal fun IconLabelDemo() {
    var isPlaying by rememberSaveable { mutableStateOf(false) }
    RisoButton(onClick = { isPlaying = !isPlaying }) {
        RisoIconLabel(if (isPlaying) "Pause" else "Play") {
            RisoGlyph(if (isPlaying) RisoGlyphKind.Pause else RisoGlyphKind.Play)
        }
    }
}

@Composable
internal fun NumberDemo() {
    var value by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("Enter a percentage") }
    Text(result)
    RisoNumberEntry(
        value = value,
        onValueChange = { value = it },
        submitLabel = "Apply",
        onSubmit = { result = "Applied $it%" },
        allowNegative = true,
        allowDecimals = true,
        range = -MAX_PERCENT..MAX_PERCENT,
        errorMessage = "Enter a value from −100 to 100",
    ) { "$it%" }
}

@Composable
internal fun ColumnScope.AutoSizeDemo() {
    Text("Fit to width")
    Text(
        text = "12:34",
        style = RisoTheme.typography.heading.copy(lineHeight = TextUnit.Unspecified),
        autoSize = RisoTextAutoSize(minFontSize = 12.sp, maxFontSize = 96.sp),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
internal fun WindowColorsDemo() {
    RisoWindowColors()
    Text("Window colors follow the palette")
}
