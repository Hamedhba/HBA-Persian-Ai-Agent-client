package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.localization.LocalComplianceStrings
import com.example.localization.LocalSearchManagerStrings
import com.example.localization.LocalUpdateStrings
import com.example.localization.complianceStringsForLanguage
import com.example.localization.searchManagerStringsForLanguage
import com.example.localization.stringsForLanguage
import com.example.localization.updateStringsForLanguage

private val HbaLightColorScheme = lightColorScheme(
    primary = GoldPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = GoldPrimaryContainerLight,
    onPrimaryContainer = GoldOnPrimaryContainerLight,
    secondary = ObsidianBlack,
    onSecondary = Color.White,
    secondaryContainer = ChampagneSurfaceVariantLight,
    onSecondaryContainer = CharcoalInk,
    tertiary = GoldAccent,
    onTertiary = ObsidianBlack,
    background = IvoryBackgroundLight,
    onBackground = CharcoalInk,
    surface = PearlSurfaceLight,
    onSurface = CharcoalInk,
    surfaceVariant = ChampagneSurfaceVariantLight,
    onSurfaceVariant = WarmSlate,
    outline = WarmOutlineLight,
    outlineVariant = WarmOutlineSubtleLight,
    error = CrimsonError,
    onError = Color.White,
)

private val HbaDarkColorScheme = darkColorScheme(
    primary = GoldPrimaryDark,
    onPrimary = GoldOnPrimaryDark,
    primaryContainer = GoldContainerDark,
    onPrimaryContainer = GoldOnContainerDark,
    secondary = GoldAccent,
    onSecondary = ObsidianBlack,
    secondaryContainer = GraphiteSurfaceVariantDark,
    onSecondaryContainer = Color(0xFFF3EFE6),
    tertiary = GoldShimmer,
    onTertiary = ObsidianBlack,
    background = ObsidianBackgroundDark,
    onBackground = Color(0xFFF4F1EA),
    surface = OnyxSurfaceDark,
    onSurface = Color(0xFFF4F1EA),
    surfaceVariant = GraphiteSurfaceVariantDark,
    onSurfaceVariant = Color(0xFFB5AE9E),
    outline = DarkOutline,
    outlineVariant = Color(0xFF26231C),
    error = CrimsonErrorDark,
    onError = ObsidianBlack,
)

val HbaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HbaPersianAiTheme(
    darkTheme: Boolean = false,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) HbaDarkColorScheme else HbaLightColorScheme
    val strings = stringsForLanguage(language)
    val complianceStrings = complianceStringsForLanguage(language)
    val updateStrings = updateStringsForLanguage(language)
    val searchManagerStrings = searchManagerStringsForLanguage(language)

    CompositionLocalProvider(
        LocalLayoutDirection provides language.layoutDirection,
        LocalAppStrings provides strings,
        LocalComplianceStrings provides complianceStrings,
        LocalUpdateStrings provides updateStrings,
        LocalSearchManagerStrings provides searchManagerStrings,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typographyForLanguage(language),
            shapes = HbaShapes,
            content = content,
        )
    }
}
