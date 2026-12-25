package dev.telly.launcher.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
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
private class SwirlFrame(val appsOnly: Boolean, val bitmap: Bitmap, val eye: GazeEye, val center: Offset, val scale: Float, size: Size) {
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

    /** Solo la interfaz (sin el fondo), para poder llevársela y dejar la imagen quieta. */
    private var uiLayer: GraphicsLayer? = null

    private var textures: VortexTextures? = null

    /** Prepara el remolino antes de que haga falta, para que la animación empiece al instante. */
    suspend fun prepare() {
        if (textures == null) textures = withContext(Dispatchers.Default) { VortexTextures() }
    }

    /** Giro de los iris del fondo, en grados, mientras se tragan las apps. */
    val spin: Float
        get() = if (frame?.appsOnly == true) 540f * progress * progress else 0f

    /** Va en la interfaz: guarda lo que dibuja y la oculta mientras se ve su copia deformada. */
    @Composable
    fun Modifier.swirlSource(): Modifier {
        val layer = rememberGraphicsLayer()
        SideEffect { uiLayer = layer }
        return this
            .graphicsLayer { alpha = if (frame?.appsOnly == true) 0f else 1f }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
    }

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
        if (pack.swirlAppsOnly) prepare()
        val bitmap = if (pack.swirlAppsOnly) {
            runCatching { uiLayer?.toImageBitmap()?.asAndroidBitmap() }.getOrNull()
        } else {
            capture(activity)
        }
        if (bitmap != null) {
            val scale = max(size.width / pack.base.width, size.height / pack.base.height)
            val left = (size.width - pack.base.width * scale) / 2f
            val look = gaze.target?.let { Offset((it.x - left) / scale, it.y / scale) }
            val center = eye.irisCenter(look) * scale + Offset(left, 0f)
            progress = 0f
            frame = SwirlFrame(pack.swirlAppsOnly, bitmap, eye, center, scale, size)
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
        Canvas(Modifier.fillMaxSize()) {
            val vortex = textures
            if (current.appsOnly && vortex != null) drawAppsSwirl(current, progress, vortex) else drawSwirl(current, progress)
        }
    }
}

/** La imagen se queda a la vista; solo las apps giran y desaparecen dentro del ojo. */
private fun DrawScope.drawAppsSwirl(frame: SwirlFrame, p: Float, textures: VortexTextures) {
    // La imagen se apaga hacia las orillas y el rostro queda visible alrededor del ojo.
    val dark = (p / 0.45f).coerceAtMost(1f)
    drawRect(
        Brush.radialGradient(
            0f to Color.Transparent,
            0.10f to Color.Black.copy(alpha = 0.15f * dark),
            0.45f to Color.Black.copy(alpha = 0.40f * dark),
            1f to Color.Black.copy(alpha = 0.80f * dark),
            center = frame.center,
            radius = frame.reach,
        ),
    )
    drawVortex(frame, p, textures.back, turn = 640f)
    drawMesh(frame, p)
    drawVortex(frame, p, textures.front, turn = 760f)
}

/** Un brazo del remolino: posición, ancho (en radianes), color y opacidad. */
private class Arm(val at: Float, val width: Float, val color: Color, val alpha: Float)

private object Vortex {
    private val smoke = Color(0xFF6B7280)
    private val crimson = Color(0xFFA3121C)
    private val shadow = Color.Black

    /** Detrás de las apps: humo y rojo, visibles aunque la imagen sea oscura. */
    val BACK = List(6) { i ->
        val at = i / 6f
        listOf(
            Arm(at, 0.26f, shadow, 0.5f),
            Arm(at + 0.055f, 0.13f, if (i % 2 == 0) crimson else smoke, if (i % 2 == 0) 0.55f else 0.34f),
            Arm(at + 0.095f, 0.035f, if (i % 2 == 0) smoke else crimson, 0.6f),
        )
    }.flatten()

    /** Delante: sombras que envuelven las apps y las arrastran. */
    val FRONT = List(4) { i ->
        listOf(Arm(i / 4f + 0.02f, 0.20f, shadow, 0.55f), Arm(i / 4f + 0.06f, 0.025f, crimson, 0.7f))
    }.flatten()
}

private const val ARM_STEPS = 60
private const val TEXTURE_SIZE = 1024

/** El remolino ya dibujado: girar una textura es mucho más ligero que trazar los brazos en cada cuadro. */
private class VortexTextures {
    val back = render(Vortex.BACK)
    val front = render(Vortex.FRONT)

    /** Brazos en espiral, anchos por fuera y afilados al llegar al ojo. */
    private fun render(arms: List<Arm>): ImageBitmap {
        val image = ImageBitmap(TEXTURE_SIZE, TEXTURE_SIZE)
        val middle = TEXTURE_SIZE / 2f
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(middle * 2f, middle * 2f)) {
            for (arm in arms) {
                val path = Path()
                // Ida por un borde del brazo y vuelta por el otro.
                for (step in 0..ARM_STEPS * 2 + 1) {
                    val back = step > ARM_STEPS
                    val f = (if (back) ARM_STEPS * 2 + 1 - step else step) / ARM_STEPS.toFloat()
                    val radius = middle * (0.02f + 0.98f * f * f)
                    val half = arm.width * (0.25f + 0.75f * f) * (if (back) -1f else 1f)
                    val a = arm.at * 2f * PI.toFloat() + (1f - f) * 4.6f + half
                    val x = middle + radius * cos(a)
                    val y = middle + radius * sin(a)
                    if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, arm.color, alpha = arm.alpha)
            }
            // Más ligero cerca del ojo, para que el rostro se siga viendo.
            drawRect(
                Brush.radialGradient(
                    0.05f to Color.Black.copy(alpha = 0.30f),
                    0.16f to Color.Black.copy(alpha = 0.45f),
                    0.42f to Color.Black,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
        image.prepareToDraw()
        return image
    }
}

private fun DrawScope.drawVortex(frame: SwirlFrame, p: Float, texture: ImageBitmap, turn: Float) {
    val strength = (p / 0.18f).coerceAtMost(1f) * ((1f - p) / 0.14f).coerceIn(0f, 1f)
    if (strength <= 0f) return
    val size = frame.reach * 2f / TEXTURE_SIZE * (1.25f - 0.75f * p * p)
    withTransform({
        translate(frame.center.x, frame.center.y)
        rotate(turn * (0.35f * p + 0.65f * p * p), Offset.Zero)
        scale(size, size, Offset.Zero)
        translate(-TEXTURE_SIZE / 2f, -TEXTURE_SIZE / 2f)
    }) { drawImage(texture, alpha = strength) }
}

private fun DrawScope.drawMesh(frame: SwirlFrame, p: Float) {
    frame.update(p)
    drawIntoCanvas {
        it.nativeCanvas.drawBitmapMesh(frame.bitmap, COLUMNS, ROWS, frame.vertices, 0, null, 0, null)
    }
}

/** Toda la pantalla, incluida la imagen, entra en el ojo. */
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
    drawMesh(frame, p)
    // Oscurece lo que se va tragando y añade brazos de sombra que giran hacia el ojo.
    drawRect(Color.Black, alpha = 0.55f * p)
    drawArms(frame, p)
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

/** Brazos de sombra que giran hacia el ojo. */
private fun DrawScope.drawArms(frame: SwirlFrame, p: Float) {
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
}
