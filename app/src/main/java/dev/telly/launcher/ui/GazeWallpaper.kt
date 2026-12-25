package dev.telly.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

/** Centro (en px de la pantalla) del elemento con foco: hacia ahí miran los ojos. */
@Stable
class GazeState {
    var target by mutableStateOf<Offset?>(null)
}

/** Avisa a [gaze] dónde está este elemento mientras él, o algo dentro de él, tiene el foco. */
fun Modifier.gazeTarget(gaze: GazeState): Modifier = composed {
    val tracker = remember(gaze) {
        object {
            var coordinates: LayoutCoordinates? = null
            var focused = false

            fun update() {
                val c = coordinates ?: return
                if (focused && c.isAttached) {
                    gaze.target = c.positionInRoot() + Offset(c.size.width / 2f, c.size.height / 2f)
                }
            }
        }
    }
    onFocusChanged {
        tracker.focused = it.hasFocus
        tracker.update()
    }.onGloballyPositioned {
        // También se llama al desplazar la lista: la mirada acompaña a la tarjeta.
        tracker.coordinates = it
        tracker.update()
    }
}

// Rostro original dibujado para Telly, en un lienzo de 960 x 540.
private const val W = 960f
private const val H = 540f
private const val EYE_Y = 172f
private const val EYE_LEFT = 392f
private const val EYE_RIGHT = 568f

private const val HAIR_BACK = "M480 -70 C300 -70 232 50 238 215 C243 360 214 470 180 560 L780 560 C746 470 717 360 722 215 C728 50 660 -70 480 -70 Z"
private const val NECK = "M408 400 L408 480 C400 520 340 535 300 560 L660 560 C620 535 560 520 552 480 L552 400 Z"
private const val FACE = "M480 -20 C365 -20 310 60 312 190 C314 300 350 385 405 435 C435 461 460 468 480 468 C500 468 525 461 555 435 C610 385 646 300 648 190 C650 60 595 -20 480 -20 Z"
private const val FACE_SHADE = "M480 -20 C595 -20 650 60 648 190 C646 300 610 385 555 435 C525 461 500 468 480 468 C540 420 590 330 585 215 C582 120 550 40 480 -20 Z"
private const val HAIR_FRONT = "M480 -70 C320 -70 285 60 303 240 C312 150 340 92 410 62 C500 74 640 80 664 240 C678 60 640 -70 480 -70 Z"
private const val NOSE = "M498 190 C500 225 516 248 511 262 C504 275 482 276 466 268"
private const val MOUTH = "M428 340 C452 326 468 328 480 333 C492 328 508 326 532 340 C508 368 452 368 428 340 Z"
private const val MOUTH_LINE = "M428 340 C455 346 505 346 532 340"
/** Ceja y ojo izquierdos, alrededor de (0, 0); los derechos son su espejo. */
private const val BROW = "M-62 -42 C-38 -66 8 -68 52 -48 C10 -54 -34 -52 -62 -42 Z"
private const val EYE = "M-56 5 C-34 -31 24 -35 54 3 C30 27 -30 29 -56 5 Z"
private const val LID = "M-58 5 C-34 -33 24 -37 55 3"
private const val CREASE = "M-50 -16 C-28 -42 22 -44 50 -14"

private const val IRIS_R = 24f
private const val TRAVEL_X = 25f
private const val TRAVEL_Y = 11f
/** Distancia a la que la mirada llega a la mitad de su recorrido. */
private const val HALF_TRAVEL = 110f

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

/** Punto al que miran los ojos, en px de pantalla, con movimiento suave entre un elemento y otro. */
@Composable
internal fun rememberGaze(gaze: GazeState): () -> Offset? {
    val target = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(gaze) {
        snapshotFlow { gaze.target }.filterNotNull().collectLatest {
            if (!started) {
                target.snapTo(it)
                started = true
            } else {
                target.animateTo(it, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }
    return { target.value.takeIf { started } }
}

/** Rostro cuyos ojos siguen a la app seleccionada y parpadean de vez en cuando. */
@Composable
fun GazeWallpaper(gaze: GazeState) {
    val lookAt = rememberGaze(gaze)
    val blink = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2_500, 6_500))
            blink.animateTo(1f, tween(80))
            blink.animateTo(0f, tween(140))
        }
    }

    // Dos capas: el rostro no se vuelve a dibujar cuando solo se mueven los ojos.
    FaceLayer()
    EyesLayer(lookAt = lookAt, blink = { blink.value })
}

/** Dibuja en coordenadas del lienzo 960 x 540, cubriendo toda la pantalla. */
private inline fun DrawScope.onArtboard(block: DrawScope.() -> Unit) {
    val s = max(size.width / W, size.height / H)
    withTransform({
        translate((size.width - W * s) / 2f, 0f)
        scale(s, s, Offset.Zero)
    }) { block() }
}

@Composable
private fun FaceLayer() {
    val hairBack = remember { path(HAIR_BACK) }
    val neck = remember { path(NECK) }
    val face = remember { path(FACE) }
    val faceShade = remember { path(FACE_SHADE) }
    val hairFront = remember { path(HAIR_FRONT) }
    val nose = remember { path(NOSE) }
    val mouth = remember { path(MOUTH) }
    val mouthLine = remember { path(MOUTH_LINE) }

    // Fuera de pantalla: la GPU guarda el resultado y no recalcula los trazos en cada cuadro.
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(Brush.linearGradient(listOf(Color(0xFF10152E), Color(0xFF34265A), Color(0xFF10152E))))
        onArtboard {
            drawPath(hairBack, Color(0xFF0B0D1A))
            drawPath(neck, Color(0xFF7D4A4C))
            drawPath(face, Color(0xFFC08670))
            drawPath(faceShade, Color(0xFF9C6460))
            drawPath(hairFront, Color(0xFF14172A))
            drawPath(nose, Color(0xFF7D4A4C), style = Stroke(5f, cap = StrokeCap.Round))
            drawPath(mouth, Color(0xFF8E3B46))
            drawPath(mouthLine, Color(0xFF5A2430), style = Stroke(3f, cap = StrokeCap.Round))
        }
        // Oscurece hacia abajo para que las apps y los títulos se lean bien.
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.10f),
                0.45f to Color.Black.copy(alpha = 0.25f),
                0.75f to Color.Black.copy(alpha = 0.70f),
            ),
        )
    }
}

@Composable
private fun EyesLayer(lookAt: () -> Offset?, blink: () -> Float) {
    val brow = remember { path(BROW) }
    val eye = remember { path(EYE) }
    val lid = remember { path(LID) }
    val crease = remember { path(CREASE) }

    Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
        val s = max(size.width / W, size.height / H)
        val left = (size.width - W * s) / 2f
        // De px de pantalla a coordenadas del lienzo.
        val look = lookAt()?.let { Offset((it.x - left) / s, it.y / s) }
        val open = 1f - 0.94f * blink()
        onArtboard {
            drawEye(EYE_LEFT, 1f, look, open, brow, eye, lid, crease)
            drawEye(EYE_RIGHT, -1f, look, open, brow, eye, lid, crease)
        }
    }
}

/** Desplazamiento del iris: crece rápido cerca del ojo y se frena al llegar al borde. */
internal fun irisOffset(eye: Offset, look: Offset?): Offset {
    if (look == null) return Offset.Zero
    val d = look - eye
    val length = hypot(d.x, d.y)
    if (length < 1f) return Offset.Zero
    val amount = length / (length + HALF_TRAVEL)
    return Offset(d.x / length * amount * TRAVEL_X, d.y / length * amount * TRAVEL_Y)
}

private fun DrawScope.drawEye(
    x: Float,
    mirror: Float,
    look: Offset?,
    open: Float,
    brow: Path,
    eye: Path,
    lid: Path,
    crease: Path,
) {
    val iris = irisOffset(Offset(x, EYE_Y), look)
    withTransform({
        translate(x, EYE_Y)
        scale(mirror, 1f, Offset.Zero)
    }) {
        drawPath(brow, Color(0xFF14172A))
        drawPath(crease, Color(0xFF7D4A4C), style = Stroke(3f, cap = StrokeCap.Round))
        withTransform({ scale(1f, open, Offset(0f, 6f)) }) {
            clipPath(eye) {
                drawRect(Color(0xFFE9E4E6), Offset(-60f, -40f), Size(120f, 80f))
                // El espejo invierte el eje X, así que el desplazamiento se compensa.
                val c = Offset(iris.x * mirror, iris.y - 2f)
                drawCircle(Color(0xFF173B45), IRIS_R, c)
                drawCircle(Color(0xFF3E8C93), IRIS_R - 4f, c)
                drawCircle(Color(0xFF0A0C12), 11f, c)
                drawCircle(Color.White.copy(alpha = 0.9f), 5f, c + Offset(-8f * mirror, -8f))
                // Sombra del párpado sobre el ojo.
                drawPath(lid, Color.Black.copy(alpha = 0.22f), style = Stroke(16f))
            }
            drawPath(lid, Color(0xFF0B0D1A), style = Stroke(7f, cap = StrokeCap.Round))
        }
    }
}
