// The theme and its token classes are one family; keeping them together keeps the API readable.
@file:Suppress("CompositionLocalAllowlist", "OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Suppress("MagicNumber")
private val DEFAULT_DISABLED_COLOR = Color(0xFF666666)

/**
 * The colors every Riso component draws with.
 *
 * The defaults are pure black on white, so every state is legible on a monochrome e-ink display.
 *
 * @property background Fills the area behind all surfaces.
 * @property surface Fills cards, controls and dialogs.
 * @property content Draws text, glyphs and checked states.
 * @property outline Draws the persistent borders of surfaces and controls.
 * @property disabled Draws the content and borders of disabled controls.
 */
@Immutable
public data class RisoColors(
    val background: Color = Color.White,
    val surface: Color = Color.White,
    val content: Color = Color.Black,
    val outline: Color = Color.Black,
    val disabled: Color = DEFAULT_DISABLED_COLOR,
)

/**
 * The text styles Riso components use.
 *
 * @property body Styles running text and field values.
 * @property label Styles control labels and button text.
 * @property title Styles dialog titles such as [RisoPickerDialog].
 * @property supporting Styles helper and secondary text.
 * @property heading Styles screen titles in [RisoTopBar] and large display values such as [RisoTimePicker]'s time.
 * @property subheading Styles section titles, [RisoPinField] digits, and state messages such as [RisoEmptyState] and
 * [RisoLoadingState].
 */
@Immutable
public data class RisoTypography(
    val body: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
    val label: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    val title: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    val supporting: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    val heading: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    val subheading: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
)

/**
 * The spacing scale used for padding and gaps.
 *
 * @property extraSmall The tightest gap, between a label and its control.
 * @property small The gap between related items, and how far a full-width row keeps its content from its edges.
 * @property medium The standard content padding.
 * @property large The gap between groups.
 * @property extraLarge The gap between sections.
 * @property smallMedium The padding inside a compact item, such as a list row or a banner.
 * @property huge Generous spacing around content that stands alone.
 */
@Immutable
public data class RisoSpacing(
    val extraSmall: Dp = 4.dp,
    val small: Dp = 8.dp,
    val medium: Dp = 16.dp,
    val large: Dp = 24.dp,
    val extraLarge: Dp = 32.dp,
    val smallMedium: Dp = 12.dp,
    val huge: Dp = 48.dp,
)

/**
 * The border widths used for outlines. The focus ring's black band follows [strong] and its white band follows
 * [standard], staying at least 2dp and 1dp wide unless a control's outline leaves less room, so focus stays visible
 * however thin or heavy the outlines are.
 *
 * @property standard The width of resting outlines.
 * @property strong The width of focused, selected and strongly emphasized outlines, and of glyph strokes.
 */
@Immutable
public data class RisoBorders(val standard: Dp = 1.dp, val strong: Dp = 2.dp)

/**
 * The corner shapes of surfaces and controls.
 *
 * @property surface The shape of surfaces, cards and dialogs.
 * @property control The shape of buttons, fields and toggles.
 */
@Immutable
public data class RisoShapes(
    val surface: CornerBasedShape = RoundedCornerShape(0.dp),
    val control: CornerBasedShape = RoundedCornerShape(4.dp),
)

/**
 * The sizes and breakpoints that templates and controls lay out with.
 *
 * @property minimumTouchTarget The smallest interactive area of any control.
 * @property singlePaneMaxWidth The widest a single pane grows.
 * @property dialogMaxWidth The widest a dialog or scaffold content area grows.
 * @property dialogWidthFraction The fraction of the window width a dialog fills.
 * @property dialogHeightFraction The maximum fraction of the window height a dialog uses, and the height
 * [RisoDialogHeight.Fill] fills.
 * @property twoPaneBreakpoint The minimum width at which [RisoLayoutMode.Auto] shows two panes side by side.
 * @property twoPaneMinimumHeight The minimum height at which [RisoLayoutMode.Auto] shows two panes side by side.
 * @property paneGap The gap between two panes, side by side or stacked.
 * @property screenPadding The padding around a scaffold's content.
 * @property checkboxSize The size of a checkbox's box.
 * @property radioButtonSize The diameter of a radio button.
 * @property switchWidth The width of a switch's track.
 * @property switchHeight The height of a switch's track.
 * @property switchThumbSize The size of a switch's thumb, centered vertically in the track.
 * @property glyphSize The size of a [RisoGlyph] whose modifier sets none.
 * @property disclosureSize The default size of a [RisoDisclosure] triangle.
 * @property checkMarkSize The size of the check inside a checkbox, a selected choice button or a selected palette
 * color.
 * @property stackedPaneBreakpoint The minimum height at which [RisoLayoutMode.Auto] stacks two panes in an area that's
 * taller than it is wide. Set it to [Dp.Infinity] to keep [RisoLayoutMode.Auto] from stacking.
 * @property stackedPaneMinimumWidth The minimum width at which [RisoLayoutMode.Auto] stacks two panes.
 */
@Immutable
public data class RisoLayoutTokens(
    val minimumTouchTarget: Dp = 48.dp,
    val singlePaneMaxWidth: Dp = 720.dp,
    val dialogMaxWidth: Dp = 1120.dp,
    val dialogWidthFraction: Float = 0.9f,
    val dialogHeightFraction: Float = 0.9f,
    val twoPaneBreakpoint: Dp = 840.dp,
    val twoPaneMinimumHeight: Dp = 480.dp,
    val paneGap: Dp = 24.dp,
    val screenPadding: Dp = 32.dp,
    val checkboxSize: Dp = 24.dp,
    val radioButtonSize: Dp = 24.dp,
    val switchWidth: Dp = 48.dp,
    val switchHeight: Dp = 32.dp,
    val switchThumbSize: Dp = 24.dp,
    val glyphSize: Dp = 24.dp,
    val disclosureSize: Dp = 16.dp,
    val checkMarkSize: Dp = 16.dp,
    val stackedPaneBreakpoint: Dp = 840.dp,
    val stackedPaneMinimumWidth: Dp = 480.dp,
)

/**
 * How text fields show an error. A field's own parameters override these.
 *
 * @property showErrorGlyph Whether a field in error draws [RisoGlyphKind.Error] at the end of its input box. A field
 * too narrow for both the glyph and its text hides the glyph.
 * @property showFallbackError Whether a field in error that has no supporting text shows a generic localized message
 * below its input box. The message is announced either way.
 */
@Immutable
@Suppress("BooleanPropertyNaming")
public data class RisoFieldTokens(val showErrorGlyph: Boolean = true, val showFallbackError: Boolean = true)

/** Default token values and presets for [RisoTheme]. */
public object RisoThemeDefaults {
    /** The default black-on-white colors. */
    public val colors: RisoColors = RisoColors()

    /** A black background, charcoal surfaces, white content and outlines, and light gray disabled controls. */
    @Suppress("MagicNumber")
    public val darkColors: RisoColors = RisoColors(
        background = Color.Black,
        surface = Color(0xFF111111),
        content = Color.White,
        outline = Color.White,
        disabled = Color(0xFF999999),
    )

    /** The default text styles. */
    public val typography: RisoTypography = RisoTypography()

    /** The default spacing scale. */
    public val spacing: RisoSpacing = RisoSpacing()

    /** The default border widths. */
    public val borders: RisoBorders = RisoBorders()

    /** The default corner shapes. */
    public val shapes: RisoShapes = RisoShapes()

    /** The default layout sizes and breakpoints. */
    public val layout: RisoLayoutTokens = RisoLayoutTokens()

    /** The default text field error display. */
    public val fields: RisoFieldTokens = RisoFieldTokens()

    /**
     * Selects [colors] or [darkColors] from Android's current light or dark theme.
     *
     * @return [darkColors] when Android is in dark theme, or [colors] otherwise.
     */
    @Composable
    @ReadOnlyComposable
    public fun systemThemeColors(): RisoColors = if (isSystemInDarkTheme()) darkColors else colors
}

private val LocalRisoColors = staticCompositionLocalOf { RisoThemeDefaults.colors }
private val LocalRisoTypography = staticCompositionLocalOf { RisoThemeDefaults.typography }
private val LocalRisoSpacing = staticCompositionLocalOf { RisoThemeDefaults.spacing }
private val LocalRisoBorders = staticCompositionLocalOf { RisoThemeDefaults.borders }
private val LocalRisoShapes = staticCompositionLocalOf { RisoThemeDefaults.shapes }
private val LocalRisoLayout = staticCompositionLocalOf { RisoThemeDefaults.layout }
internal val LocalRisoPaging = staticCompositionLocalOf { RisoPaging() }
private val LocalRisoFields = staticCompositionLocalOf { RisoThemeDefaults.fields }

/** Reads the tokens provided by the nearest enclosing [RisoTheme]. */
public object RisoTheme {
    /** Paging defaults inherited from the nearest theme. */
    public val paging: RisoPaging
        @Composable @ReadOnlyComposable
        get() = LocalRisoPaging.current

    /** The current colors. */
    public val colors: RisoColors
        @Composable @ReadOnlyComposable
        get() = LocalRisoColors.current

    /** The current text styles. */
    public val typography: RisoTypography
        @Composable @ReadOnlyComposable
        get() = LocalRisoTypography.current

    /** The current spacing scale. */
    public val spacing: RisoSpacing
        @Composable @ReadOnlyComposable
        get() = LocalRisoSpacing.current

    /** The current border widths. */
    public val borders: RisoBorders
        @Composable @ReadOnlyComposable
        get() = LocalRisoBorders.current

    /** The current corner shapes. */
    public val shapes: RisoShapes
        @Composable @ReadOnlyComposable
        get() = LocalRisoShapes.current

    /** The current layout sizes and breakpoints. */
    public val layout: RisoLayoutTokens
        @Composable @ReadOnlyComposable
        get() = LocalRisoLayout.current

    /** The current text field error display. */
    public val fields: RisoFieldTokens
        @Composable @ReadOnlyComposable
        get() = LocalRisoFields.current
}

/**
 * Provides Riso tokens to [content] and maps them onto [MaterialTheme], so Material text and containers match.
 * Every Material color role takes a Riso color: `background` uses [RisoColors.background], containers and surfaces use
 * [RisoColors.surface], outlines use [RisoColors.outline], primary/secondary/tertiary/error/inverseSurface roles
 * use [RisoColors.content] (with their `on*` and inverse content roles using [RisoColors.surface]), and other content
 * uses [RisoColors.content]. The scrim uses the darker of [RisoColors.content] and [RisoColors.background].
 * It also provides [RisoColors.content] as the default content color.
 *
 * Each token group can be replaced independently. Pass [RisoThemeDefaults.darkColors] for a dark theme or
 * [RisoThemeDefaults.systemThemeColors] to follow Android's theme.
 *
 * A group that isn't passed keeps the value of the theme around this one, so a nested theme changes only what it
 * names: `RisoTheme(paging = RisoTheme.paging.copy(keys = false))` keeps the colors and the type of the screen it is
 * on. Outside any theme, that value is the one in [RisoThemeDefaults], or `RisoPaging()` for [paging]. To go back to
 * a default inside another theme, pass it: `RisoTheme(colors = RisoThemeDefaults.colors)`.
 *
 * @param colors The colors to provide.
 * @param typography The text styles to provide.
 * @param spacing The spacing scale to provide.
 * @param borders The border widths to provide.
 * @param shapes The corner shapes to provide.
 * @param layout The layout sizes and breakpoints to provide.
 * @param fields How text fields show an error.
 * @param paging Paging for all descendants. Use `RisoTheme.paging.copy(...)` to override individual settings.
 * @param content The UI that reads these tokens.
 */
@Composable
public fun RisoTheme(
    colors: RisoColors = RisoTheme.colors,
    typography: RisoTypography = RisoTheme.typography,
    spacing: RisoSpacing = RisoTheme.spacing,
    borders: RisoBorders = RisoTheme.borders,
    shapes: RisoShapes = RisoTheme.shapes,
    layout: RisoLayoutTokens = RisoTheme.layout,
    fields: RisoFieldTokens = RisoTheme.fields,
    paging: RisoPaging = RisoTheme.paging,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalRisoColors provides colors,
        LocalRisoTypography provides typography,
        LocalRisoSpacing provides spacing,
        LocalRisoBorders provides borders,
        LocalRisoShapes provides shapes,
        LocalRisoLayout provides layout,
        LocalRisoFields provides fields,
        LocalRisoPaging provides paging,
        LocalContentColor provides colors.content,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColors(),
            typography = Typography(
                bodyLarge = typography.body,
                labelLarge = typography.label,
                titleLarge = typography.title,
                bodySmall = typography.supporting,
                headlineMedium = typography.heading,
                titleMedium = typography.subheading,
            ),
            shapes = Shapes(
                extraSmall = shapes.control,
                small = shapes.control,
                medium = shapes.surface,
                large = shapes.surface,
                extraLarge = shapes.surface,
            ),
            content = content,
        )
    }
}

// Material draws tonal elevation by tinting the surface, so the tint is the surface itself and elevation changes
// nothing. Calling ColorScheme directly avoids inheriting light-only defaults if Material adds roles later.
private fun RisoColors.toMaterialColors() = ColorScheme(
    primary = content,
    onPrimary = surface,
    primaryContainer = surface,
    onPrimaryContainer = content,
    inversePrimary = surface,
    secondary = content,
    onSecondary = surface,
    secondaryContainer = surface,
    onSecondaryContainer = content,
    tertiary = content,
    onTertiary = surface,
    tertiaryContainer = surface,
    onTertiaryContainer = content,
    background = background,
    onBackground = content,
    surface = surface,
    onSurface = content,
    surfaceVariant = surface,
    onSurfaceVariant = content,
    surfaceTint = surface,
    inverseSurface = content,
    inverseOnSurface = surface,
    error = content,
    onError = surface,
    errorContainer = surface,
    onErrorContainer = content,
    outline = outline,
    outlineVariant = outline,
    scrim = scrimColor(),
    surfaceBright = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = surface,
    surfaceContainerLow = surface,
    surfaceContainerLowest = surface,
    surfaceDim = surface,
    primaryFixed = surface,
    primaryFixedDim = surface,
    onPrimaryFixed = content,
    onPrimaryFixedVariant = content,
    secondaryFixed = surface,
    secondaryFixedDim = surface,
    onSecondaryFixed = content,
    onSecondaryFixedVariant = content,
    tertiaryFixed = surface,
    tertiaryFixedDim = surface,
    onTertiaryFixed = content,
    onTertiaryFixedVariant = content,
)

private fun RisoColors.scrimColor(): Color {
    val backgroundOpaque = background.opaqueOrNull()
    val contentOpaque = content.opaqueOrNull()
    return when {
        backgroundOpaque == null -> contentOpaque ?: content
        contentOpaque == null -> backgroundOpaque
        backgroundOpaque.relativeLuminance() < contentOpaque.relativeLuminance() -> backgroundOpaque
        else -> contentOpaque
    }
}

private fun Color.opaqueOrNull(): Color? = takeIf { isSpecified && alpha > 0f }?.copy(alpha = 1f)
