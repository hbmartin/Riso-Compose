// The theme and its token classes are one family; keeping them together keeps the API readable.
@file:Suppress("CompositionLocalAllowlist", "OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
 * @property accent Reinforces selection. It never carries meaning on its own.
 */
@Immutable
public data class RisoColors(
    val background: Color = Color.White,
    val surface: Color = Color.White,
    val content: Color = Color.Black,
    val outline: Color = Color.Black,
    val disabled: Color = DEFAULT_DISABLED_COLOR,
    val accent: Color = Color.Black,
)

/**
 * The text styles Riso components use.
 *
 * @property body Styles running text and field values.
 * @property label Styles control labels and button text.
 * @property title Styles screen and dialog titles.
 * @property supporting Styles helper and secondary text.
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
)

/**
 * The spacing scale used for padding and gaps.
 *
 * @property extraSmall The tightest gap, between a label and its control.
 * @property small The gap between related items.
 * @property medium The standard content padding.
 * @property large The gap between groups.
 * @property extraLarge The gap between sections.
 */
@Immutable
public data class RisoSpacing(
    val extraSmall: Dp = 4.dp,
    val small: Dp = 8.dp,
    val medium: Dp = 16.dp,
    val large: Dp = 24.dp,
    val extraLarge: Dp = 32.dp,
)

/**
 * The border widths used for outlines. The focus ring's black band follows [strong] and its white band follows
 * [standard], but they never get thinner than 2dp and 1dp, so focus stays visible however thin the outlines are.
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
 * @property dialogWidthFraction The fraction of the window width a picker dialog fills.
 * @property dialogHeightFraction The fraction of the window height a picker dialog fills.
 * @property twoPaneBreakpoint The minimum width at which [RisoLayoutMode.Auto] shows two panes.
 * @property twoPaneMinimumHeight The minimum height at which [RisoLayoutMode.Auto] shows two panes.
 * @property paneGap The gap between two panes.
 * @property screenPadding The padding around a scaffold's content.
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
)

/** The default token values [RisoTheme] uses when a caller does not supply its own. */
public object RisoThemeDefaults {
    /** The default black-on-white colors. */
    public val colors: RisoColors = RisoColors()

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
}

private val LocalRisoColors = staticCompositionLocalOf { RisoThemeDefaults.colors }
private val LocalRisoTypography = staticCompositionLocalOf { RisoThemeDefaults.typography }
private val LocalRisoSpacing = staticCompositionLocalOf { RisoThemeDefaults.spacing }
private val LocalRisoBorders = staticCompositionLocalOf { RisoThemeDefaults.borders }
private val LocalRisoShapes = staticCompositionLocalOf { RisoThemeDefaults.shapes }
private val LocalRisoLayout = staticCompositionLocalOf { RisoThemeDefaults.layout }

/** Reads the tokens provided by the nearest enclosing [RisoTheme]. */
public object RisoTheme {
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
}

/**
 * Provides Riso tokens to [content] and maps them onto a light [MaterialTheme], so Material text and containers match.
 * It also provides [RisoColors.content] as the default content color.
 *
 * Each token group can be replaced independently. The theme is light-only.
 *
 * @param colors The colors to provide.
 * @param accent Overrides [RisoColors.accent] without replacing the other colors.
 * @param typography The text styles to provide.
 * @param spacing The spacing scale to provide.
 * @param borders The border widths to provide.
 * @param shapes The corner shapes to provide.
 * @param layout The layout sizes and breakpoints to provide.
 * @param content The UI that reads these tokens.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoTheme(
    colors: RisoColors = RisoThemeDefaults.colors,
    accent: Color = colors.accent,
    typography: RisoTypography = RisoThemeDefaults.typography,
    spacing: RisoSpacing = RisoThemeDefaults.spacing,
    borders: RisoBorders = RisoThemeDefaults.borders,
    shapes: RisoShapes = RisoThemeDefaults.shapes,
    layout: RisoLayoutTokens = RisoThemeDefaults.layout,
    content: @Composable () -> Unit,
) {
    val resolvedColors = colors.copy(accent = accent)
    CompositionLocalProvider(
        LocalRisoColors provides resolvedColors,
        LocalRisoTypography provides typography,
        LocalRisoSpacing provides spacing,
        LocalRisoBorders provides borders,
        LocalRisoShapes provides shapes,
        LocalRisoLayout provides layout,
        LocalContentColor provides resolvedColors.content,
    ) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = resolvedColors.content,
                onPrimary = resolvedColors.surface,
                secondary = resolvedColors.content,
                onSecondary = resolvedColors.surface,
                background = resolvedColors.background,
                onBackground = resolvedColors.content,
                surface = resolvedColors.surface,
                onSurface = resolvedColors.content,
                outline = resolvedColors.outline,
                error = resolvedColors.content,
                onError = resolvedColors.surface,
                surfaceVariant = resolvedColors.surface,
                surfaceContainerLowest = resolvedColors.surface,
                surfaceContainerLow = resolvedColors.surface,
                surfaceContainer = resolvedColors.surface,
                surfaceContainerHigh = resolvedColors.surface,
                surfaceContainerHighest = resolvedColors.surface,
            ),
            typography = Typography(
                bodyLarge = typography.body,
                labelLarge = typography.label,
                titleLarge = typography.title,
                bodySmall = typography.supporting,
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
