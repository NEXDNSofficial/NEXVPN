package com.example.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.model.AppLanguage
import com.example.core.model.GlassThemeStyle
import java.util.Locale

private val NexObsidianColorScheme =
  darkColorScheme(
    primary = NexNeonPurple,
    onPrimary = NexWhite,
    primaryContainer = NexElectricPurple,
    onPrimaryContainer = NexWhite,
    secondary = NexViolet,
    onSecondary = NexBackground,
    secondaryContainer = NexSecondaryBackground,
    onSecondaryContainer = NexWhite,
    tertiary = NexSuccess,
    background = NexBackground,
    onBackground = NexWhite,
    surface = NexSecondaryBackground,
    onSurface = NexWhite,
    surfaceVariant = NexGlassSurface,
    onSurfaceVariant = NexSecondaryText,
    outline = NexGlassBorderHighlight,
    error = NexError,
    onError = NexWhite,
  )

private val NexDeepNavyColorScheme =
  NexObsidianColorScheme.copy(
    background = NexDeepNavy,
    surface = NexSecondaryBackground,
  )

private val NexShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
  )

val LocalLocalizedContext = staticCompositionLocalOf<Context> {
  error("No LocalizedContext provided")
}

@Composable
@ReadOnlyComposable
fun nexString(@StringRes resId: Int): String {
  return LocalLocalizedContext.current.getString(resId)
}

@Composable
@ReadOnlyComposable
fun nexString(@StringRes resId: Int, vararg args: Any): String {
  return LocalLocalizedContext.current.getString(resId, *args)
}

@Composable
fun NexVpnTheme(
  language: AppLanguage = AppLanguage.PERSIAN,
  themeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN_GLASS,
  content: @Composable () -> Unit,
) {
  val baseContext = LocalContext.current
  val localizedContext =
    remember(baseContext, language) {
      val locale = Locale(language.code)
      val config = Configuration(baseContext.resources.configuration)
      config.setLocale(locale)
      config.setLayoutDirection(locale)
      baseContext.createConfigurationContext(config)
    }
  val layoutDirection =
    if (language == AppLanguage.PERSIAN) LayoutDirection.Rtl else LayoutDirection.Ltr
  val colorScheme =
    when (themeStyle) {
      GlassThemeStyle.OBSIDIAN_GLASS -> NexObsidianColorScheme
      GlassThemeStyle.DEEP_NAVY_GLASS -> NexDeepNavyColorScheme
    }

  CompositionLocalProvider(
    LocalLayoutDirection provides layoutDirection,
    LocalLocalizedContext provides localizedContext,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = NexVpnTypography,
      shapes = NexShapes,
      content = content,
    )
  }
}
