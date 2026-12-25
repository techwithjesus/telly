package dev.telly.launcher.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private const val DURATION_MS = 1_000f
/** La app se abre un poco antes del final: su ventana tarda en aparecer más que lo que falta. */
private const val LAUNCH_AT = 0.92f
private const val COLUMNS = 80
private const val ROWS = 45
private const val TURNS = 1.35f

/** Captura de la pantalla que se deforma como una malla hacia el ojo. */
private class SwirlFrame(val bitmap: Bitmap, val eye: GazeEye, val center: Offset, val scale: Float, size: Size) {
    val radius = FloatArray((COLUMNS + 1) * (ROWS + 1))
    val angle = FloatArray(radius.size)
    val vertices = FloatArray(radius.size * 2)
    val reach = hypot(max(center.x, size.width - center.x), max(center.y, size.height - center.y))

    init {
        var i = 0
        for (row in 0..ROWS) for (column in 0..COLUMNS) {
            val dx = size.width * column / COLUMNS - center.x
            val dy = size.height * row / ROWS - center.y
            radius[i] = hypot(dx, dy)
            angle[i] = atan2(dy, dx)
            i++
        }
    }

    fun update(progress: Float) {
        for (i in radius.indices) {
            // Lo cercano al ojo entra primero y arrastra a lo demás.
            val local = (progress * 1.45f - 0.45f * radius[i] / reach).coerceIn(0f, 1f)
            val r = radius[i] * (1f - local * local * local)
            val a = angle[i] + TURNS * 2f * PI.toFloat() * local * local
            vertices[i * 2] = center.x + r * cos(a)
            vertices[i * 2 + 1] = center.y + r * sin(a)
        }
    }
}

/** Remolino que mete toda la pantalla en un ojo del fondo antes de abrir una app. */
@Stable
class SwirlState {
    private var frame by mutableStateOf<SwirlFrame?>(null)
    private var progress by mutableFloatStateOf(0f)

    /** Desde que se elige la app hasta que Telly deja de verse: se ignora el control. */
    var active by mutableStateOf(false)
        private set

    /** Anima y llama a [launch]. Si no se puede capturar la pantalla, abre la app sin animación. */
    suspend fun play(activity: Activity, pack: GazePack, eye: GazeEye, gaze: GazeState, launch: () -> Unit) {
        if (active) return
        active = true
        var launched = false
        val view = activity.window.decorView
        val size = Size(view.width.toFloat(), view.height.toFloat())
        val bitmap = capture(activity)
        if (bitmap != null) {
            val scale = max(size.width / pack.base.width, size.height / pack.base.height)
            val left = (size.width - pack.base.width * scale) / 2f
            val look = gaze.target?.let { Offset((it.x - left) / scale, it.y / scale) }
            val center = eye.irisCenter(look) * scale + Offset(left, 0f)
            progress = 0f
            frame = SwirlFrame(bitmap, eye, center, scale, size)
            val start = withFrameNanos { it }
            while (progress < 1f) {
                withFrameNanos { progress = ((it - start) / 1e6f / DURATION_MS).coerceAtMost(1f) }
                if (!launched && progress >= LAUNCH_AT) {
                    launched = true
                    launch()
                }
            }
        }
        if (!launched) launch()
    }

    fun reset() {
        frame = null
        active = false
    }

    private suspend fun capture(activity: Activity): Bitmap? = suspendCancellableCoroutine { next ->
        val view = activity.window.decorView
        runCatching {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(activity.window, bitmap, { result ->
                next.resume(bitmap.takeIf { result == PixelCopy.SUCCESS })
            }, Handler(Looper.getMainLooper()))
        }.onFailure { next.resume(null) }
    }

    @Composable
    fun Overlay() {
        val current = frame ?: return
        Canvas(Modifier.fillMaxSize()) { drawSwirl(current, progress) }
    }
}

private fun DrawScope.drawSwirl(frame: SwirlFrame, p: Float) {
    drawRect(Color.Black)
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFF2A0508), Color(0xFF0A0306), Color.Black),
            center = frame.center,
            radius = frame.reach * 0.6f,
        ),
        alpha = 1f - p.pow(4),
    )
    frame.update(p)
    drawIntoCanvas {
        it.nativeCanvas.drawBitmapMesh(frame.bitmap, COLUMNS, ROWS, frame.vertices, 0, null, 0, null)
    }
    // Oscurece lo que se va tragando y añade brazos de sombra que giran hacia el ojo.
    drawRect(Color.Black, alpha = 0.55f * p)
    val strength = (p / 0.25f).coerceAtMost(1f) * ((1f - p) / 0.2f).coerceIn(0f, 1f)
    repeat(7) { arm ->
        val path = Path()
        for (step in 0..28) {
            val f = step / 28f
            val r = frame.reach * f * f * (1.15f - 0.75f * p)
            val a = arm * 2f * PI.toFloat() / 7f + p * 7f + (1f - f) * (1.5f + 4f * p)
            val x = frame.center.x + r * cos(a)
            val y = frame.center.y + r * sin(a)
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val dark = arm % 3 != 0
        drawPath(
            path,
            if (dark) Color.Black else Color(0xFF4A0A10),
            alpha = strength * if (dark) 0.55f else 0.4f,
            style = Stroke(width = if (dark) 46f else 14f, cap = StrokeCap.Round),
        )
    }
    // El iris queda a la vista girando, crece y al final se cierra.
    val appear = (p / 0.15f).coerceAtMost(1f)
    val close = 1f - ((p - 0.8f) / 0.2f).coerceIn(0f, 1f).pow(2)
    val iris = frame.eye.iris
    val grow = frame.scale * (1f + 1.4f * p) * close
    withTransform({
        translate(frame.center.x, frame.center.y)
        rotate(540f * p * p, Offset.Zero)
        scale(frame.eye.irisSize.width / iris.width * grow, frame.eye.irisSize.height / iris.height * grow, Offset.Zero)
        translate(-iris.width / 2f, -iris.height / 2f)
    }) {
        drawImage(iris, dstSize = IntSize(iris.width, iris.height), alpha = appear, filterQuality = FilterQuality.Medium)
    }
}
