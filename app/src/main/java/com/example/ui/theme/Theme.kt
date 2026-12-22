package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.AppThemeMode

private val DarkColorScheme =
  darkColorScheme(
    primary = OmniWhite,
    onPrimary = OmniDark,
    primaryContainer = OmniDarkCard,
    onPrimaryContainer = OmniDarkText,
    secondary = OmniAccentCyan,
    background = OmniDarkBackground,
    surface = OmniDarkSurface,
    surfaceVariant = OmniDarkCard,
    outline = OmniDarkBorder,
    onBackground = OmniDarkText,
    onSurface = OmniDarkText,
    onSurfaceVariant = OmniDarkTextSecondary
  )

private val LightColorScheme =
  lightColorScheme(
    primary = OmniDark,
    onPrimary = OmniWhite,
    primaryContainer = OmniGrayCard,
    onPrimaryContainer = OmniDark,
    secondary = OmniAccentBlue,
    background = OmniWhite,
    surface = OmniWhite,
    surfaceVariant = OmniGrayCard,
    outline = OmniGrayBorder,
    onBackground = OmniGrayTextDark,
    onSurface = OmniGrayTextDark,
    onSurfaceVariant = OmniGrayText
  )

@Composable
fun OmniTheme(
  themeMode: AppThemeMode = AppThemeMode.LIGHT,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val darkTheme = when (themeMode) {
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
    AppThemeMode.SYSTEM -> systemDark
  }

  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit
) = OmniTheme(themeMode = if (darkTheme) AppThemeMode.DARK else AppThemeMode.LIGHT, dynamicColor = dynamicColor, content = content)
