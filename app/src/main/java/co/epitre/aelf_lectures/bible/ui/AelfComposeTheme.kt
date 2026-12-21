package co.epitre.aelf_lectures.bible.ui

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import co.epitre.aelf_lectures.R
import co.epitre.aelf_lectures.settings.SettingsActivity

/**
 * Wraps Compose content in a Material theme that matches the app's native shell
 * (app bar popup menus and the settings screen), not the system theme.
 *
 * The app picks its theme in [co.epitre.aelf_lectures.base.BaseActivity] from
 * the in-app "Mode nuit" preference, so Compose must not trust
 * `isSystemInDarkTheme()`: with the preference on "day" but the system in dark
 * mode (or vice versa) the Compose surfaces would render in the wrong mode.
 *
 * The palette mirrors the AppCompat theme: surfaces use the window background
 * (the "shell" colors) and text uses the drawer/primary text color, which is
 * why popups look like the settings screen rather than pure Material 3.
 */
@Composable
fun AelfComposeTheme(
    content: @Composable () -> Unit
) {
    val dark = aelfIsDarkTheme()
    val accent = if (dark) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)
    val background = if (dark) colorResource(R.color.dark_aelf_shell_background)
    else colorResource(R.color.light_aelf_shell_background)
    val text = if (dark) colorResource(R.color.dark_aelf_shell_text)
    else colorResource(R.color.light_aelf_shell_text)

    // Dropdowns and bottom sheets are drawn with surfaceContainer/surface
    // (M3 applies tonal elevation on top of `surface`), so every container role
    // has to be pinned explicitly or popups drift back toward pure Material 3.
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = colorResource(R.color.dark_aelf_lecture_background),
            background = background,
            onBackground = text,
            surface = background,
            onSurface = text,
            surfaceVariant = Color(0xFF47474C),
            onSurfaceVariant = colorResource(R.color.dark_aelf_shell_text_muted),
            outline = colorResource(R.color.dark_aelf_shell_text_muted),
            outlineVariant = Color(0xFF5A5A5E),
            surfaceContainerLowest = background,
            surfaceContainerLow = background,
            surfaceContainer = background,
            surfaceContainerHigh = background,
            surfaceContainerHighest = Color(0xFF3A3A3F),
            surfaceBright = background,
            inverseSurface = colorResource(R.color.light_aelf_shell_background),
            inverseOnSurface = colorResource(R.color.light_aelf_shell_text),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = colorResource(R.color.light_aelf_lecture_background),
            background = background,
            onBackground = text,
            surface = background,
            onSurface = text,
            surfaceVariant = colorResource(R.color.light_aelf_lecture_background_darker),
            onSurfaceVariant = Color(0xFF605E59),
            outline = Color(0xFF605E59),
            outlineVariant = colorResource(R.color.light_aelf_lecture_background_darker),
            surfaceContainerLowest = background,
            surfaceContainerLow = background,
            surfaceContainer = background,
            surfaceContainerHigh = background,
            surfaceContainerHighest = colorResource(R.color.light_aelf_lecture_background_darker),
            surfaceBright = background,
            inverseSurface = colorResource(R.color.dark_aelf_shell_background),
            inverseOnSurface = colorResource(R.color.dark_aelf_shell_text),
        )
    }
    MaterialTheme(colorScheme = colorScheme, typography = aelfTypography, content = content)
}

private val aelfTypography = Typography(
    displayLarge = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    displayMedium = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    displaySmall = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    headlineLarge = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    headlineMedium = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    headlineSmall = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    titleLarge = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    titleMedium = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    titleSmall = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    bodyLarge = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    bodyMedium = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    bodySmall = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    labelLarge = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    labelMedium = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    labelSmall = TextStyle(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
)

/** True when the app is in night mode, honouring the in-app preference. */
@Composable
fun aelfIsDarkTheme(): Boolean = when (aelfDesiredDisplayMode()) {
    "night" -> true
    "day" -> false
    else -> {
        val uiMode = LocalConfiguration.current.uiMode
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}

/** The app's own night-mode preference (auto/day/night), defaulting to auto. */
@Composable
private fun aelfDesiredDisplayMode(): String {
    val context = LocalContext.current.applicationContext
    val defaultMode = context.getString(R.string.pref_disp_night_mode_v2_def)
    return PreferenceManager.getDefaultSharedPreferences(context)
        .getString(SettingsActivity.KEY_PREF_DISP_NIGHT_MODE_V2, defaultMode) ?: defaultMode
}