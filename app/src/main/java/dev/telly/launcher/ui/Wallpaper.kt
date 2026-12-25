package dev.telly.launcher.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import dev.telly.launcher.R

data class GradientWallpaper(val id: String, @StringRes val nameRes: Int, val colors: List<Color>)

object Wallpapers {
    const val DEFAULT_ID = "midnight"
    const val CUSTOM_ID = "custom"
    /** Rostro que sigue con la mirada a la app seleccionada. */
    const val GAZE_ID = "gaze"
    /** Lo mismo con una imagen del usuario preparada en capas (ver [GazePack]). */
    const val GAZE_PACK_ID = "gaze_pack"

    val gradients = listOf(
        GradientWallpaper("midnight", R.string.wallpaper_midnight, listOf(Color(0xFF0B1026), Color(0xFF1D2B64), Color(0xFF0B1026))),
        GradientWallpaper("ocean", R.string.wallpaper_ocean, listOf(Color(0xFF02111B), Color(0xFF0F4C5C), Color(0xFF061A23))),
        GradientWallpaper("sunset", R.string.wallpaper_sunset, listOf(Color(0xFF1A0B1F), Color(0xFF5B1E4A), Color(0xFF8A3B12))),
        GradientWallpaper("forest", R.string.wallpaper_forest, listOf(Color(0xFF07140D), Color(0xFF1B3B2A), Color(0xFF0A1A10))),
        GradientWallpaper("graphite", R.string.wallpaper_graphite, listOf(Color(0xFF101114), Color(0xFF2B2E36), Color(0xFF101114))),
    )

    fun gradient(id: String): GradientWallpaper = gradients.firstOrNull { it.id == id } ?: gradients.first()
}

@Composable
fun WallpaperBackground(wallpaperId: String, image: ImageBitmap?, gazePack: GazePack?, gaze: GazeState, spin: () -> Float) {
    if (wallpaperId == Wallpapers.GAZE_ID) {
        GazeWallpaper(gaze)
    } else if (wallpaperId == Wallpapers.GAZE_PACK_ID && gazePack != null) {
        GazePackWallpaper(gazePack, gaze, spin)
    } else if (wallpaperId == Wallpapers.CUSTOM_ID && image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Oscurece la imagen para que el texto y los banners se lean bien.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.7f)))),
        )
    } else {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(Wallpapers.gradient(wallpaperId).colors)))
    }
}
