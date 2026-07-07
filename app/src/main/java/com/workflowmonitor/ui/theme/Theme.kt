package com.workflowmonitor.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ── GitHub-inspired dark palette ──────────────────────────────────────────────
val GhBackground     = Color(0xFF0D1117)
val GhSurface        = Color(0xFF161B22)
val GhSurfaceElev    = Color(0xFF21262D)
val GhBorder         = Color(0xFF30363D)
val GhPrimary        = Color(0xFF238636)
val GhAccent         = Color(0xFF58A6FF)
val GhText           = Color(0xFFE6EDF3)
val GhTextSecondary  = Color(0xFF8B949E)
val GhTextMuted      = Color(0xFF484F58)
val GhDanger         = Color(0xFFDA3633)
val GhWarning        = Color(0xFFD29922)
val GhSuccess        = Color(0xFF3FB950)
val GhRunning        = Color(0xFF388BFD)
val GhFailed         = Color(0xFFF85149)
val GhCancelled      = Color(0xFF8B949E)
val GhQueued         = Color(0xFFD29922)

// ── Light palette ─────────────────────────────────────────────────────────────
val LightBackground  = Color(0xFFFFFFFF)
val LightSurface     = Color(0xFFF6F8FA)
val LightBorder      = Color(0xFFD0D7DE)
val LightPrimary     = Color(0xFF1A7F37)
val LightAccent      = Color(0xFF0969DA)
val LightText        = Color(0xFF1F2328)
val LightTextSec     = Color(0xFF656D76)
val LightDanger      = Color(0xFFCF222E)
val LightWarning     = Color(0xFF9A6700)
val LightSuccess     = Color(0xFF1A7F37)
val LightRunning     = Color(0xFF0969DA)
val LightFailed      = Color(0xFFCF222E)

private val DarkColorScheme = darkColorScheme(
    primary          = GhPrimary,
    onPrimary        = Color.White,
    secondary        = GhAccent,
    onSecondary      = Color.White,
    background       = GhBackground,
    onBackground     = GhText,
    surface          = GhSurface,
    onSurface        = GhText,
    surfaceVariant   = GhSurfaceElev,
    onSurfaceVariant = GhTextSecondary,
    outline          = GhBorder,
    error            = GhDanger,
    onError          = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary          = LightPrimary,
    onPrimary        = Color.White,
    secondary        = LightAccent,
    onSecondary      = Color.White,
    background       = LightBackground,
    onBackground     = LightText,
    surface          = LightSurface,
    onSurface        = LightText,
    surfaceVariant   = LightBackground,
    onSurfaceVariant = LightTextSec,
    outline          = LightBorder,
    error            = LightDanger,
    onError          = Color.White,
)

@Composable
fun WorkflowMonitorTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography  = Typography(),
        content     = content,
    )
}

// Semantic color helpers accessible from composables
val ColorScheme.statusRunning  get() = if (this == DarkColorScheme) GhRunning  else LightRunning
val ColorScheme.statusSuccess  get() = if (this == DarkColorScheme) GhSuccess  else LightSuccess
val ColorScheme.statusFailed   get() = if (this == DarkColorScheme) GhFailed   else LightFailed
val ColorScheme.statusCancelled get() = GhCancelled
val ColorScheme.statusQueued   get() = GhQueued
val ColorScheme.warning        get() = if (this == DarkColorScheme) GhWarning  else LightWarning
val ColorScheme.textMuted      get() = if (this == DarkColorScheme) GhTextMuted else LightTextSec
