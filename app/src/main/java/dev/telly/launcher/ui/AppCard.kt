package dev.telly.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

private val CardShape = RoundedCornerShape(10.dp)

/**
 * Tarjeta 16:9 de una app. Muestra el banner de TV si existe; si no, icono + nombre.
 * Con foco, el nombre aparece debajo de la tarjeta (sin tapar el banner).
 * OK abre la app; mantener OK o pulsar Menú abre las opciones.
 */
@Composable
fun AppCard(
    app: HomeApp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    Column(modifier) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interaction,
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.1f),
            border = CardDefaults.border(
                // Borde tenue para que los banners oscuros no se pierdan en el fondo.
                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), shape = CardShape),
                focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Menu) {
                        if (event.type == KeyEventType.KeyUp) onLongClick()
                        true
                    } else {
                        false
                    }
                },
        ) {
            if (app.banner != null) {
                Image(
                    bitmap = app.banner,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(fallbackColor(app.packageName))
                        .padding(8.dp),
                ) {
                    Spacer(Modifier.weight(1f))
                    Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        // El espacio está siempre reservado para que las filas no "salten" al mover el foco.
        Text(
            text = app.label,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .alpha(if (focused && app.banner != null) 1f else 0f),
        )
    }
}

/** Color estable por paquete para las apps sin banner. */
private fun fallbackColor(packageName: String): Color =
    Color.hsv(((packageName.hashCode() and 0x7fffffff) % 360).toFloat(), 0.45f, 0.38f)
