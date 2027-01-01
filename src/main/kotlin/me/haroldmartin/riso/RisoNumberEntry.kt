package me.haroldmartin.riso

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import java.math.BigDecimal
import java.text.DecimalFormatSymbols

/**
 * An editable quantity with an on-screen keypad, validation and a submit button. No system keyboard opens.
 * Use [RisoPinField] for secret digits. Keep [value] with rememberSaveable to survive rotation.
 *
 * @param value Editable digits with optional leading minus and period as the decimal point. May be incomplete.
 * @param onValueChange Receives the edited string, including intermediate values like "-" or "1.".
 * @param submitLabel Localized action name.
 * @param onSubmit Receives the exact number only when the input is complete and in range.
 * @param modifier Applied to the whole control.
 * @param allowDecimals Show the locale's decimal separator and allow fractional values.
 * @param allowNegative Allow changing the sign.
 * @param range Inclusive limits, or null for any value.
 * @param enabled Whether input and submission are available.
 * @param errorMessage Localized message for invalid values.
 * @param valueFormatter Formats the localized display string, for example to append units.
 */
@Composable
public fun RisoNumberEntry(
    value: String,
    onValueChange: (String) -> Unit,
    submitLabel: String,
    onSubmit: (BigDecimal) -> Unit,
    modifier: Modifier = Modifier,
    allowDecimals: Boolean = false,
    allowNegative: Boolean = false,
    range: ClosedRange<BigDecimal>? = null,
    enabled: Boolean = true,
    errorMessage: String = stringResource(R.string.riso_invalid_input),
    valueFormatter: @Composable (String) -> String = { it },
) {
    require(range?.isEmpty() != true) { "The range must not be empty" }
    val locale = LocalConfiguration.current.locales[0]
    val separator = remember(locale) { DecimalFormatSymbols.getInstance(locale).decimalSeparator }
    val input = NumericInput(value = value, decimals = allowDecimals, negative = allowNegative, separator = separator)
    val number = input.number()?.takeIf { range == null || it in range }
    val error = errorMessage.takeIf { number == null && !input.isIncomplete }
    val submit = { if (enabled && number != null) onSubmit(number) }
    val edit: (Char) -> Unit = { key -> input.edit(key)?.let(onValueChange) }
    Column(
        modifier = modifier.onKeyEvent { event -> enabled && input.handle(event, edit, submit) },
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        Text(
            text = valueFormatter(value.replace(oldChar = '.', newChar = separator).ifEmpty { "—" }),
            style = RisoTheme.typography.title.copy(textDirection = TextDirection.ContentOrLtr),
            modifier = Modifier
                .fillMaxWidth()
                .risoFocusRing()
                .focusable(enabled = enabled)
                .ringSpace()
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    if (error != null) error(error)
                },
        )
        if (error != null) Text(text = error, style = RisoTheme.typography.supporting)
        // Keep the familiar numeric key order in both writing directions.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            NumberKeys(input = input, enabled = enabled, onKey = edit)
        }
        RisoButton(
            onClick = submit,
            enabled = enabled && number != null,
            modifier = Modifier.fillMaxWidth(),
            emphasis = RisoButtonEmphasis.Strong,
        ) { Text(text = submitLabel) }
    }
}

@Composable
private fun NumberKeys(input: NumericInput, enabled: Boolean, onKey: (Char) -> Unit) {
    val spacing = RisoTheme.spacing.extraSmall
    val sign = if (input.negative) '-' else ' '
    val point = if (input.decimals) input.separator else ' '
    listOf("123", "456", "789", "${sign}0$point", "⌫").forEach { keys ->
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            keys.forEach { key ->
                val description = keyDescription(key)
                if (key == ' ') {
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    // A key with nothing to do keeps its focus: pressing the decimal point turns that very key off.
                    RisoButtonBody(
                        onClick = { onKey(key) },
                        enabled = enabled && input.edit(key) != null,
                        isFocusKept = enabled,
                        modifier = Modifier.weight(1f).fillMaxHeight().semantics {
                            description?.let { contentDescription = it }
                        },
                        contentPadding = PaddingValues(spacing),
                    ) { Text(text = key.toString()) }
                }
            }
        }
    }
}

@Composable
@ReadOnlyComposable
private fun keyDescription(key: Char): String? = when (key) {
    '⌫' -> stringResource(R.string.riso_erase_digit)
    '-' -> stringResource(R.string.riso_change_sign)
    else -> null
}

@Suppress("BooleanPropertyNaming")
internal class NumericInput(val value: String, val decimals: Boolean, val negative: Boolean, val separator: Char) {
    val isIncomplete: Boolean get() = value.isEmpty() || value == "-" || value.endsWith('.')

    private fun isPoint(char: Char): Boolean = decimals && char == '.'

    fun number(): BigDecimal? {
        val unsigned = if (negative) value.removePrefix("-") else value
        val valid = unsigned.all { it in '0'..'9' || isPoint(it) }
        return if (valid && !isIncomplete) value.toBigDecimalOrNull() else null
    }

    fun edit(key: Char): String? = when {
        key == '⌫' -> value.takeIf { it.isNotEmpty() }?.dropLast(1)

        key == '-' && negative -> if (value.startsWith('-')) value.drop(1) else "-$value"

        key == separator || key == '.' -> when {
            !decimals || '.' in value -> null
            value.isEmpty() || value == "-" -> value + "0."
            else -> "$value."
        }

        else -> key.digitToIntOrNull()?.let { value + it }
    }

    @Suppress("NoCallbacksInFunctions")
    fun handle(event: KeyEvent, edit: (Char) -> Unit, submit: () -> Unit): Boolean {
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val key = event.key
        val char = when (key) {
            Key.Backspace -> '⌫'
            Key.NumPadDot -> separator
            else -> event.utf16CodePoint.toChar()
        }
        val isSubmit = key == Key.Enter || key == Key.NumPadEnter
        val isHandled = isSubmit || this.edit(char) != null
        if (isHandled && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
            if (isSubmit) submit() else edit.invoke(char)
        }
        return isHandled
    }
}
