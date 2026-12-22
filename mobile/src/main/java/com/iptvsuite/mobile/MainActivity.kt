package com.iptvsuite.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme { MobileApp() }
        }
    }
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FB0FF),
    onPrimary = Color(0xFF002A6B),
    primaryContainer = Color(0xFF123B8C),
    onPrimaryContainer = Color(0xFFD8E6FF),
    secondary = Color(0xFFB39DFF),
    background = Color(0xFF0A1022),
    surface = Color(0xFF0A1022),
    surfaceVariant = Color(0xFF16213F),
    onSurfaceVariant = Color(0xFFB4C0E3),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1555E0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color(0xFF001B4D),
    secondary = Color(0xFF6A3DF0),
    background = Color(0xFFF6F8FF),
    surface = Color(0xFFF6F8FF),
    surfaceVariant = Color(0xFFE5EBFA),
    onSurfaceVariant = Color(0xFF45506F),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
