package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.types.AccentTheme

val MikasaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun darkSchemeForAccent(accent: AccentTheme): ColorScheme {
    return when (accent) {
        AccentTheme.VIOLET_INDIGO -> darkColorScheme(
            primary = MikasaViolet,
            onPrimary = Color(0xFF150836),
            primaryContainer = MikasaVioletContainer,
            onPrimaryContainer = TextPrimaryDark,
            secondary = AuroraBlue,
            onSecondary = Color(0xFF062538),
            secondaryContainer = AuroraBlueContainer,
            onSecondaryContainer = TextPrimaryDark,
            tertiary = SakuraPink,
            onTertiary = Color(0xFF360B22),
            background = MidnightVoid,
            onBackground = TextPrimaryDark,
            surface = TwilightSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = ElevatedCardSurface,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLow = TwilightSurface,
            surfaceContainer = ElevatedCardSurface,
            surfaceContainerHigh = ElevatedCardHigh,
            outline = SoftBorderViolet,
            outlineVariant = Color(0xFF272346),
            error = StatusRose,
            onError = Color(0xFF330611)
        )
        AccentTheme.CYAN_NEBULA -> darkColorScheme(
            primary = NebulaCyan,
            onPrimary = Color(0xFF042233),
            primaryContainer = NebulaCyanContainer,
            onPrimaryContainer = TextPrimaryDark,
            secondary = NebulaIndigo,
            onSecondary = Color(0xFF10133B),
            secondaryContainer = Color(0xFF222554),
            onSecondaryContainer = TextPrimaryDark,
            tertiary = MikasaViolet,
            background = MidnightVoid,
            onBackground = TextPrimaryDark,
            surface = TwilightSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = ElevatedCardSurface,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLow = TwilightSurface,
            surfaceContainer = ElevatedCardSurface,
            surfaceContainerHigh = ElevatedCardHigh,
            outline = Color(0xFF284160),
            outlineVariant = Color(0xFF1D2D45),
            error = StatusRose,
            onError = Color(0xFF330611)
        )
        AccentTheme.SAKURA_PULSE -> darkColorScheme(
            primary = SakuraPink,
            onPrimary = Color(0xFF380720),
            primaryContainer = SakuraPinkContainer,
            onPrimaryContainer = TextPrimaryDark,
            secondary = SakuraViolet,
            onSecondary = Color(0xFF24093B),
            secondaryContainer = Color(0xFF371C54),
            onSecondaryContainer = TextPrimaryDark,
            tertiary = AuroraBlue,
            background = MidnightVoid,
            onBackground = TextPrimaryDark,
            surface = TwilightSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = ElevatedCardSurface,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLow = TwilightSurface,
            surfaceContainer = ElevatedCardSurface,
            surfaceContainerHigh = ElevatedCardHigh,
            outline = Color(0xFF522A4C),
            outlineVariant = Color(0xFF361E38),
            error = StatusRose,
            onError = Color(0xFF330611)
        )
    }
}

private fun lightSchemeForAccent(accent: AccentTheme): ColorScheme {
    val primary = when (accent) {
        AccentTheme.VIOLET_INDIGO -> MikasaPurple
        AccentTheme.CYAN_NEBULA -> Color(0xFF6D5BFF)
        AccentTheme.SAKURA_PULSE -> Color(0xFFB84DFF)
    }
    val secondary = when (accent) {
        AccentTheme.VIOLET_INDIGO -> MikasaLavenderAccent
        AccentTheme.CYAN_NEBULA -> Color(0xFF38BDF8)
        AccentTheme.SAKURA_PULSE -> Color(0xFFEC4899)
    }
    val tertiary = when (accent) {
        AccentTheme.VIOLET_INDIGO -> MikasaPurpleBright
        AccentTheme.CYAN_NEBULA -> MikasaPurple
        AccentTheme.SAKURA_PULSE -> Color(0xFFF472B6)
    }
    val container = when (accent) {
        AccentTheme.VIOLET_INDIGO -> LavenderMist
        AccentTheme.CYAN_NEBULA -> Color(0xFFE6ECFF)
        AccentTheme.SAKURA_PULSE -> Color(0xFFF9E4FA)
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = container,
        onPrimaryContainer = MikasaPurpleDeep,
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFEDE7FF),
        onSecondaryContainer = TextPrimaryLight,
        tertiary = tertiary,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF5E9FF),
        onTertiaryContainer = TextPrimaryLight,
        background = LavenderCanvas,
        onBackground = TextPrimaryLight,
        surface = PureWhiteCard,
        onSurface = TextPrimaryLight,
        surfaceVariant = LavenderGlassSurface,
        onSurfaceVariant = TextSecondaryLight,
        surfaceContainerLow = PureWhiteCard,
        surfaceContainer = LavenderGlassSurface,
        surfaceContainerHigh = LavenderCardHigh,
        outline = LavenderBorder,
        outlineVariant = LavenderBorderSoft,
        error = Color(0xFFE11D48),
        onError = Color.White
    )
}

@Composable
fun MikasaAITheme(
    darkTheme: Boolean = false,
    accentTheme: AccentTheme = AccentTheme.VIOLET_INDIGO,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        darkSchemeForAccent(accentTheme)
    } else {
        lightSchemeForAccent(accentTheme)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MikasaTypography,
        shapes = MikasaShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MikasaAITheme(darkTheme = darkTheme, content = content)
}
