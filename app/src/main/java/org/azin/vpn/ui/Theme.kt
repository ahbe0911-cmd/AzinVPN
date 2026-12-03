package org.azin.vpn.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

val Mint = Color(0xFF16C7AE)
val Navy = Color(0xFF102D46)
private val dark = darkColorScheme(primary = Color(0xFF65DDC9), onPrimary = Color(0xFF00382F), primaryContainer = Color(0xFF154A45), onPrimaryContainer = Color(0xFFB6F5E7), background = Color(0xFF101D28), surface = Color(0xFF162938), surfaceVariant = Color(0xFF203746), onSurface = Color(0xFFE6F0F4), onSurfaceVariant = Color(0xFFB4C7D1), outline = Color(0xFF637E8B))
private val light = lightColorScheme(primary = Color(0xFF006B60), onPrimary = Color.White, primaryContainer = Color(0xFFC0F2E6), onPrimaryContainer = Color(0xFF003B33), background = Color(0xFFF5FAF9), surface = Color.White, surfaceVariant = Color(0xFFE4EEEB), onSurface = Navy, onSurfaceVariant = Color(0xFF405C62), outline = Color(0xFF708A8B))
@OptIn(ExperimentalTextApi::class)
@Composable fun AzinTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val family = remember(ctx.assets) { FontFamily(Font("fonts/vazirmatn_regular.ttf", ctx.assets, FontWeight.Normal), Font("fonts/vazirmatn_medium.ttf", ctx.assets, FontWeight.Medium), Font("fonts/vazirmatn_bold.ttf", ctx.assets, FontWeight.Bold)) }
    val t = Typography()
    val typography = remember(family) { t.copy(displayLarge=t.displayLarge.copy(fontFamily=family), displayMedium=t.displayMedium.copy(fontFamily=family), displaySmall=t.displaySmall.copy(fontFamily=family), headlineLarge=t.headlineLarge.copy(fontFamily=family), headlineMedium=t.headlineMedium.copy(fontFamily=family), headlineSmall=t.headlineSmall.copy(fontFamily=family), titleLarge=t.titleLarge.copy(fontFamily=family), titleMedium=t.titleMedium.copy(fontFamily=family), titleSmall=t.titleSmall.copy(fontFamily=family), bodyLarge=t.bodyLarge.copy(fontFamily=family), bodyMedium=t.bodyMedium.copy(fontFamily=family), bodySmall=t.bodySmall.copy(fontFamily=family), labelLarge=t.labelLarge.copy(fontFamily=family), labelMedium=t.labelMedium.copy(fontFamily=family), labelSmall=t.labelSmall.copy(fontFamily=family)) }
    MaterialTheme(colorScheme=if (choice==ThemeChoice.DARK || (choice==ThemeChoice.SYSTEM && isSystemInDarkTheme())) dark else light, typography=typography, content=content)
}
