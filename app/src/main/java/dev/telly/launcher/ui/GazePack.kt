package dev.telly.launcher.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.toColorInt
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.hypot
import kotlin.math.max

/** Un ojo del paquete. Las medidas están en px de la imagen base. */
class GazeEye(
    /** Iris completo, con transparencia. */
    val iris: ImageBitmap,
    val irisSize: Size,
    /** Párpados y cabello: tapa el iris y es transparente en la abertura del ojo. */
    val lid: ImageBitmap,
    val lidRect: Rect,
    val center: Offset,
    /** Recorrido del iris al mirar del todo a la derecha y del todo hacia abajo. */
    val right: Offset,
    /** Lo mismo hacia la izquierda, como distancia (se resta); puede ser distinto si algo tapa el ojo. */
    val left: Offset,
    val down: Float,
) {
    /** Centro del iris cuando el ojo mira a [look]. */
    fun irisCenter(look: Offset?): Offset {
        if (look == null) return center
        val d = look - center
        val length = hypot(d.x, d.y)
        if (length < 1f) return center
        val g = d / (length + HALF_TRAVEL)
        return center + (if (g.x < 0f) left else right) * g.x + Offset(0f, down * g.y)
    }
}

/** Imagen del usuario separada en capas para que los ojos se muevan. */
class GazePack(
    val base: ImageBitmap,
    val eyes: List<GazeEye>,
    val rain: Boolean,
    /** Color del brillo tenue de los ojos; nulo para no mostrarlo. */
    val glow: Color?,
    /** Ojo que se traga la pantalla al abrir una app; nulo para abrirla sin animación. */
    val swirlEye: Int?,
    /** El remolino se lleva solo las apps y la imagen se queda; si no, se lleva toda la pantalla. */
    val swirlAppsOnly: Boolean,
) {
    companion object {
        const val CONFIG = "gaze.json"

        /** Lee gaze.json, base.jpg, irisN.png y lidN.png; nulo si falta algo o está dañado. */
        fun load(dir: File): GazePack? = runCatching {
            fun image(name: String) = BitmapFactory.decodeFile(File(dir, name).path)!!.asImageBitmap()
            fun JSONArray.at(i: Int) = getDouble(i).toFloat()
            fun JSONObject.offset(key: String) = getJSONArray(key).let { Offset(it.at(0), it.at(1)) }

            val config = JSONObject(File(dir, CONFIG).readText())
            val eyes = config.getJSONArray("eyes")
            GazePack(
                base = image("base.jpg"),
                rain = config.optBoolean("rain"),
                glow = config.optString("glow").takeIf { it.isNotEmpty() }?.let { Color(it.toColorInt()) },
                swirlEye = config.optInt("swirlEye", -1).takeIf { it in 0 until eyes.length() },
                swirlAppsOnly = config.optString("swirl") == "apps",
                eyes = List(eyes.length()) { i ->
                    val eye = eyes.getJSONObject(i)
                    val lid = eye.getJSONArray("lid")
                    GazeEye(
                        iris = image("iris$i.png"),
                        irisSize = eye.offset("iris").let { Size(it.x, it.y) },
                        lid = image("lid$i.png"),
                        lidRect = Rect(Offset(lid.at(0), lid.at(1)), Size(lid.at(2), lid.at(3))),
                        center = eye.offset("center"),
                        right = eye.offset("right"),
                        left = eye.offset(if (eye.has("left")) "left" else "right"),
                        down = eye.getDouble("down").toFloat(),
                    )
                },
            )
        }.getOrNull()
    }
}

/** Distancia (en px de la imagen) a la que la mirada llega a la mitad de su recorrido. */
private const val HALF_TRAVEL = 220f

@Composable
fun GazePackWallpaper(pack: GazePack, gaze: GazeState, spin: () -> Float) {
    val lookAt = rememberGaze(gaze)
    // Dos capas: la imagen grande no se vuelve a dibujar cuando solo se mueven los ojos.
    Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
        onImage(pack) { drawImage(pack.base) }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
        val s = max(size.width / pack.base.width, size.height / pack.base.height)
        val look = lookAt()?.let { Offset((it.x - (size.width - pack.base.width * s) / 2f) / s, it.y / s) }
        onImage(pack) {
            pack.eyes.forEach {
                drawPackEye(it, look, spin())
                if (pack.glow != null) drawGlow(it, pack.glow)
            }
        }
    }
    if (pack.rain) Rain()
}

/** Dibuja en px de la imagen, cubriendo toda la pantalla. */
internal inline fun DrawScope.onImage(pack: GazePack, block: DrawScope.() -> Unit) {
    val s = max(size.width / pack.base.width, size.height / pack.base.height)
    withTransform({
        translate((size.width - pack.base.width * s) / 2f, 0f)
        scale(s, s, Offset.Zero)
    }) { block() }
}

private fun DrawScope.drawPackEye(eye: GazeEye, look: Offset?, spin: Float) {
    val at = eye.irisCenter(look)
    val r = eye.lidRect
    clipRect(r.left, r.top, r.right, r.bottom) {
        // Escala con transform para conservar la posición con decimales y que el giro sea suave.
        withTransform({
            rotate(spin, at)
            translate(at.x - eye.irisSize.width / 2f, at.y - eye.irisSize.height / 2f)
            scale(eye.irisSize.width / eye.iris.width, eye.irisSize.height / eye.iris.height, Offset.Zero)
        }) { drawImage(eye.iris, dstSize = IntSize(eye.iris.width, eye.iris.height), filterQuality = FilterQuality.Medium) }
        drawImage(
            eye.lid,
            dstOffset = IntOffset(r.left.toInt(), r.top.toInt()),
            dstSize = IntSize(r.width.toInt(), r.height.toInt()),
        )
    }
}
