package dev.telly.launcher.ui

import android.os.SystemClock
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.telly.launcher.BuildConfig
import dev.telly.launcher.R

enum class AppAction { Open, ToggleFavorite, MoveLeft, MoveRight, Rename, Hide, Info, Uninstall }

@Composable
fun AppOptionsDialog(app: HomeApp, onAction: (AppAction) -> Unit, onDismiss: () -> Unit) {
    MenuDialog(title = app.label, onDismiss = onDismiss) {
        MenuItem(stringResource(R.string.action_open), autoFocus = true) { onAction(AppAction.Open) }
        MenuItem(
            stringResource(if (app.isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite),
        ) { onAction(AppAction.ToggleFavorite) }
        if (app.isFavorite) {
            MenuItem(stringResource(R.string.action_move_left)) { onAction(AppAction.MoveLeft) }
            MenuItem(stringResource(R.string.action_move_right)) { onAction(AppAction.MoveRight) }
        }
        MenuItem(stringResource(R.string.action_rename)) { onAction(AppAction.Rename) }
        MenuItem(stringResource(R.string.action_hide)) { onAction(AppAction.Hide) }
        MenuItem(stringResource(R.string.action_app_info)) { onAction(AppAction.Info) }
        MenuItem(stringResource(R.string.action_uninstall)) { onAction(AppAction.Uninstall) }
    }
}

@Composable
fun RenameDialog(app: HomeApp, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(app.label, TextRange(app.label.length))) }
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    MenuDialog(title = stringResource(R.string.rename_title, app.originalLabel), onDismiss = onDismiss) {
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 20.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fieldFocus)
                .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(12.dp),
        )
        MenuItem(stringResource(R.string.rename_save)) { onSave(value.text) }
        MenuItem(stringResource(R.string.rename_reset)) { onSave(null) }
        MenuItem(stringResource(R.string.cancel)) { onDismiss() }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { fieldFocus.requestFocus() }
        keyboard?.show()
    }
}

@Composable
fun SettingsDialog(
    state: UiState,
    customWallpaperPath: String,
    onSelectWallpaper: (String) -> Unit,
    onPickImage: () -> Unit,
    onUnhide: (String) -> Unit,
    onDefaultLauncher: () -> Unit,
    onDismiss: () -> Unit,
) {
    MenuDialog(title = stringResource(R.string.settings_title), onDismiss = onDismiss) {
        SectionLabel(stringResource(R.string.settings_wallpaper))
        Wallpapers.gradients.forEachIndexed { index, wallpaper ->
            MenuItem(
                text = stringResource(wallpaper.nameRes),
                selected = state.wallpaperId == wallpaper.id,
                autoFocus = index == 0,
            ) { onSelectWallpaper(wallpaper.id) }
        }
        MenuItem(
            text = stringResource(R.string.wallpaper_gaze),
            selected = state.wallpaperId == Wallpapers.GAZE_ID,
            supporting = stringResource(R.string.wallpaper_gaze_hint),
        ) { onSelectWallpaper(Wallpapers.GAZE_ID) }
        if (state.hasGazePack) {
            MenuItem(
                text = stringResource(R.string.wallpaper_gaze_pack),
                selected = state.wallpaperId == Wallpapers.GAZE_PACK_ID,
                supporting = stringResource(R.string.wallpaper_gaze_hint),
            ) { onSelectWallpaper(Wallpapers.GAZE_PACK_ID) }
        }
        if (state.hasCustomWallpaper) {
            MenuItem(
                text = stringResource(R.string.wallpaper_custom),
                selected = state.wallpaperId == Wallpapers.CUSTOM_ID,
            ) { onSelectWallpaper(Wallpapers.CUSTOM_ID) }
        }
        MenuItem(
            text = stringResource(R.string.wallpaper_pick),
            supporting = stringResource(R.string.wallpaper_adb_hint, customWallpaperPath),
        ) { onPickImage() }

        SectionLabel(stringResource(R.string.settings_hidden))
        // Al mostrar una app oculta su fila desaparece. Pasamos el foco a la siguiente app oculta
        // (o a "Usar como launcher") para que no brinque a otra parte del menú.
        val hiddenFocus = remember(state.hiddenApps.size) { List(state.hiddenApps.size) { FocusRequester() } }
        val launcherFocus = remember { FocusRequester() }
        var refocusIndex by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(state.hiddenApps) {
            val index = refocusIndex ?: return@LaunchedEffect
            refocusIndex = null
            withFrameNanos { }
            val target = if (state.hiddenApps.isEmpty()) launcherFocus else hiddenFocus[minOf(index, state.hiddenApps.lastIndex)]
            runCatching { target.requestFocus() }
        }
        if (state.hiddenApps.isEmpty()) {
            Text(
                stringResource(R.string.settings_hidden_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        } else {
            state.hiddenApps.forEachIndexed { index, app ->
                MenuItem(stringResource(R.string.action_unhide, app.label), focusRequester = hiddenFocus[index]) {
                    refocusIndex = index
                    onUnhide(app.packageName)
                }
            }
        }

        SectionLabel(stringResource(R.string.settings_other))
        MenuItem(stringResource(R.string.settings_default_launcher), focusRequester = launcherFocus) { onDefaultLauncher() }
        Text(
            stringResource(R.string.version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Pausa mínima desde que se suelta OK para aceptar una pulsación nueva. */
private const val OK_PAUSE_MS = 250L

@Composable
private fun MenuDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // El menú se abre con OK todavía presionado: hasta que se suelte y se vuelva a pulsar, OK no cuenta.
    // Sin esto, al soltarlo se activaba la primera opción («Abrir»).
    // Algunos controles repiten la pulsación como si fuera nueva; por eso se mira cuándo empezó y se pide una pausa.
    val openedAt = remember { SystemClock.uptimeMillis() }
    var okReady by remember { mutableStateOf(false) }
    var lastIgnored by remember { mutableLongStateOf(0L) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .width(480.dp)
                .onPreviewKeyEvent { event ->
                    if (event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter) {
                        return@onPreviewKeyEvent false
                    }
                    val native = event.nativeKeyEvent
                    val isNewPress = event.type == KeyEventType.KeyDown && native.repeatCount == 0 &&
                        native.downTime >= openedAt && native.eventTime - lastIgnored > OK_PAUSE_MS
                    if (isNewPress) okReady = true
                    if (!okReady) lastIgnored = native.eventTime
                    !okReady
                },
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = Color(0xF21B1F2B), contentColor = Color.White),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .padding(20.dp)
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                )
                content()
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun MenuItem(
    text: String,
    selected: Boolean = false,
    autoFocus: Boolean = false,
    supporting: String? = null,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val focus = focusRequester ?: remember { FocusRequester() }
    ListItem(
        selected = selected,
        onClick = onClick,
        headlineContent = { Text(text) },
        supportingContent = if (supporting != null) {
            { Text(supporting) }
        } else {
            null
        },
        // Palomita para que se vea cuál opción está activa (por ejemplo, el fondo actual).
        trailingContent = if (selected) {
            { Text("✓", style = MaterialTheme.typography.titleLarge) }
        } else {
            null
        },
        modifier = Modifier.focusRequester(focus),
    )
    if (autoFocus) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { focus.requestFocus() }
        }
    }
}
