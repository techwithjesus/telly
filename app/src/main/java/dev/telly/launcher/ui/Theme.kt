package dev.telly.launcher.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import dev.telly.launcher.R

@Composable
fun TellyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFB9C8FF),
            surface = Color(0xFF1B1F2B),
            surfaceVariant = Color(0xFF2A3042),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}

/** Lanza un intent y, si la TV no lo soporta, muestra un aviso en vez de cerrarse. */
fun Context.startSafely(intent: Intent, errorMessage: String? = null) {
    try {
        startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(this, errorMessage ?: getString(R.string.error_generic), Toast.LENGTH_LONG).show()
    }
}
