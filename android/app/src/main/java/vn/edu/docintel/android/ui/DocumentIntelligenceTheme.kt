package vn.edu.docintel.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF245E49),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB5EED1),
    onPrimaryContainer = Color(0xFF052E20),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF99D5B5),
    onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF0B5139),
    onPrimaryContainer = Color(0xFFB5EED1),
)

@Composable
fun DocumentIntelligenceTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
