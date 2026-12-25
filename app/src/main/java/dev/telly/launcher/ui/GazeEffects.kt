package dev.telly.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.random.Random

/** Una capa de lluvia: las gotas cercanas son más largas, rápidas y visibles. */
private class RainLayer(count: Int, val speed: Float, val length: Float, val width: Float, val alpha: Float, random: Random) {
    val x = FloatArray(count) { random.nextFloat() }
    val phase = FloatArray(count) { random.nextFloat() }
    val pace = FloatArray(count) { 0.85f + random.nextFloat() * 0.3f }
}

/** Inclinación de la lluvia: px a la izquierda por cada px que cae. */
private const val SLANT = 0.12f

/** Segundos desde que se muestra. Se detiene solo cuando Telly no está en pantalla. */
@Composable
private fun rememberSeconds(): () -> Float {
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos {
                // Tope por cuadro: al volver de otra app la animación sigue donde estaba.
                seconds += ((it - last) / 1e9f).coerceAtMost(0.1f)
                last = it
            }
        }
    }
    return { seconds }
}

/** Lluvia en una capa propia, para no volver a dibujar la imagen en cada cuadro. */
@Composable
internal fun Rain() {
    val seconds = rememberSeconds()
    val layers = remember {
        val random = Random(7)
        listOf(
            RainLayer(45, speed = 0.75f, length = 26f, width = 1.2f, alpha = 0.16f, random),
            RainLayer(28, speed = 1.05f, length = 46f, width = 1.8f, alpha = 0.22f, random),
            RainLayer(12, speed = 1.45f, length = 80f, width = 2.6f, alpha = 0.26f, random),
        )
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
        val t = seconds()
        layers.forEach { drawRain(it, t) }
    }
}

/** Brillo fijo y tenue alrededor de un ojo. */
internal fun DrawScope.drawGlow(eye: GazeEye, color: Color) {
    val radius = eye.irisSize.height * 1.15f
    drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = 0.10f),
            0.4f to color.copy(alpha = 0.05f),
            1f to Color.Transparent,
            center = eye.center,
            radius = radius,
        ),
        radius = radius,
        center = eye.center,
        blendMode = BlendMode.Plus,
    )
}

private fun DrawScope.drawRain(layer: RainLayer, t: Float) {
    val fall = size.height + layer.length
    val points = ArrayList<Offset>(layer.x.size * 2)
    for (i in layer.x.indices) {
        val progress = layer.phase[i] + t * layer.speed * layer.pace[i]
        val turn = progress.toInt()
        val y = (progress - turn) * fall
        // Cada vez que una gota vuelve a caer lo hace en otra columna.
        val column = (layer.x[i] + turn * 0.618f) % 1f
        val x = column * (size.width + size.height * SLANT) - y * SLANT
        points += Offset(x, y)
        points += Offset(x + layer.length * SLANT, y - layer.length)
    }
    drawPoints(points, PointMode.Lines, Color(0xFFC9D6E8).copy(alpha = layer.alpha), strokeWidth = layer.width)
}
