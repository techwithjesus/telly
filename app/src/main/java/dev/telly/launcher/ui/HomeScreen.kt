package dev.telly.launcher.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.telly.launcher.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val GRID_COLUMNS = 5

/** Margen lateral de la pantalla de inicio. */
private val EDGE = 48.dp

/** Con los fondos de mirada las apps van en el tercio de abajo, de tres en tres y centradas. */
private const val GAZE_COLUMNS = 3
private val GAZE_EDGE = 132.dp
private val GAZE_LIST_HEIGHT = 228.dp

/** Sombra para que los textos se lean sobre cualquier imagen. */
private val TextShadow = Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 2f), blurRadius = 10f)

/** Desvanece la orilla de arriba al desplazar la lista, para que nada se vea cortado. */
private fun Modifier.fadeTop(list: LazyListState): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (list.canScrollBackward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
    .drawWithContent {
        drawContent()
        if (list.canScrollBackward) {
            val fade = 22.dp.toPx()
            drawRect(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black, endY = fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
fun HomeScreen(vm: LauncherViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val wallpaperImage by vm.wallpaperImage.collectAsStateWithLifecycle()
    val gazePack by vm.gazePack.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var optionsForPkg by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingPkg by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val gaze = remember { GazeState() }
    val listState = rememberLazyListState()
    val firstItemFocus = remember { FocusRequester() }
    var initialFocusDone by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setCustomWallpaper(uri)
    }

    fun findApp(pkg: String?): HomeApp? =
        pkg?.let { p -> (state.favorites + state.apps + state.hiddenApps).firstOrNull { it.packageName == p } }

    val swirl = remember { SwirlState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gazePack) { if (gazePack?.swirlAppsOnly == true) swirl.prepare() }
    var swirlJob by remember { mutableStateOf<Job?>(null) }

    fun launch(app: HomeApp) {
        val open = { context.startSafely(app.launchIntent, context.getString(R.string.error_launch, app.label)) }
        val pack = gazePack
        val eye = pack?.swirlEye?.let { pack.eyes.getOrNull(it) }
        val activity = context as? Activity
        if (pack == null || eye == null || activity == null || state.wallpaperId != Wallpapers.GAZE_PACK_ID) {
            open()
            return
        }
        if (swirl.active) return
        swirlJob = scope.launch {
            swirl.play(activity, pack, eye, gaze, open)
            // Normalmente se limpia al ocultarse Telly; esto cubre las apps que no llegan a abrirse.
            delay(2_500)
            swirl.reset()
        }
    }
    // Al volver, la pantalla de inicio debe verse normal.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        swirlJob?.cancel()
        swirl.reset()
    }

    Box(Modifier.fillMaxSize().onPreviewKeyEvent { swirl.active }) {
        WallpaperBackground(state.wallpaperId, wallpaperImage, gazePack, gaze, spin = { swirl.spin })

        if (state.loading) {
            LoadingIndicator()
        } else {
            val showsGaze = state.wallpaperId == Wallpapers.GAZE_ID ||
                (state.wallpaperId == Wallpapers.GAZE_PACK_ID && state.hasGazePack)
            val edge = if (showsGaze) GAZE_EDGE else EDGE
            val columns = if (showsGaze) GAZE_COLUMNS else GRID_COLUMNS
            Column(with(swirl) { Modifier.fillMaxSize().swirlSource() }) {
                if (showsGaze) {
                    // Barra y rostro fijos: solo se desplazan las apps, para que nunca tapen los ojos.
                    Spacer(Modifier.height(28.dp))
                    TopBar(gaze, onOpenSettings = { showSettings = true })
                    Spacer(Modifier.weight(1f))
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (showsGaze) Modifier.height(GAZE_LIST_HEIGHT).fadeTop(listState) else Modifier.weight(1f)),
                    // Sin margen lateral aquí: así la fila de favoritos se desplaza hasta la orilla de la pantalla.
                    contentPadding = PaddingValues(top = if (showsGaze) 0.dp else 28.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!showsGaze) item { TopBar(gaze, onOpenSettings = { showSettings = true }) }

                    item { SectionTitle(stringResource(R.string.favorites), edge) }
                    item {
                        if (state.favorites.isEmpty()) {
                            Text(
                                stringResource(R.string.favorites_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.padding(horizontal = edge),
                            )
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                contentPadding = PaddingValues(horizontal = edge, vertical = 12.dp),
                            ) {
                                itemsIndexed(state.favorites, key = { _, app -> app.packageName }) { index, app ->
                                    AppCard(
                                        app = app,
                                        // Al soltar OK tras mantenerlo, la tarjeta no debe abrir la app: el menú ya está en pantalla.
                                    onClick = { if (optionsForPkg == null) launch(app) },
                                        onLongClick = { optionsForPkg = app.packageName },
                                        modifier = Modifier
                                            .width(if (showsGaze) 218.dp else 240.dp)
                                            .gazeTarget(gaze)
                                            .then(if (index == 0) Modifier.focusRequester(firstItemFocus) else Modifier),
                                    )
                                }
                            }
                        }
                    }

                    item { SectionTitle(stringResource(R.string.all_apps), edge) }
                    val rows = state.apps.chunked(columns)
                    itemsIndexed(rows) { rowIndex, row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                // Más separación en los fondos de mirada: el renglón anterior sale completo de la vista.
                                .padding(start = edge, end = edge, top = 6.dp, bottom = if (showsGaze) 20.dp else 6.dp),
                        ) {
                            row.forEachIndexed { columnIndex, app ->
                                val isFirst = state.favorites.isEmpty() && rowIndex == 0 && columnIndex == 0
                                AppCard(
                                    app = app,
                                    // Al soltar OK tras mantenerlo, la tarjeta no debe abrir la app: el menú ya está en pantalla.
                                    onClick = { if (optionsForPkg == null) launch(app) },
                                    onLongClick = { optionsForPkg = app.packageName },
                                    modifier = Modifier
                                        .weight(1f)
                                        .gazeTarget(gaze)
                                        .then(if (isFirst) Modifier.focusRequester(firstItemFocus) else Modifier),
                                )
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (!initialFocusDone) {
                    withFrameNanos { }
                    runCatching { firstItemFocus.requestFocus() }
                    initialFocusDone = true
                }
            }
        }
        swirl.Overlay()
    }

    findApp(optionsForPkg)?.let { app ->
        AppOptionsDialog(
            app = app,
            onDismiss = { optionsForPkg = null },
            onAction = { action ->
                val pkg = app.packageName
                // Para reordenar, el menú se queda abierto y se puede pulsar varias veces.
                if (action != AppAction.MoveLeft && action != AppAction.MoveRight) optionsForPkg = null
                when (action) {
                    AppAction.Open -> launch(app)
                    AppAction.ToggleFavorite -> vm.toggleFavorite(pkg)
                    AppAction.MoveLeft -> vm.moveFavorite(pkg, -1)
                    AppAction.MoveRight -> vm.moveFavorite(pkg, +1)
                    AppAction.Rename -> renamingPkg = pkg
                    AppAction.Hide -> vm.setHidden(pkg, true)
                    AppAction.Info -> context.startSafely(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)),
                    )
                    AppAction.Uninstall -> context.startSafely(
                        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)),
                    )
                }
            },
        )
    }

    findApp(renamingPkg)?.let { app ->
        RenameDialog(
            app = app,
            onDismiss = { renamingPkg = null },
            onSave = { name ->
                vm.rename(app.packageName, name)
                renamingPkg = null
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            state = state,
            customWallpaperPath = vm.customWallpaperFile.absolutePath,
            onSelectWallpaper = vm::setWallpaper,
            onPickImage = {
                try {
                    imagePicker.launch(arrayOf("image/*"))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.error_no_picker, Toast.LENGTH_LONG).show()
                }
            },
            onUnhide = { vm.setHidden(it, false) },
            onDefaultLauncher = {
                context.startSafely(
                    Intent(Settings.ACTION_HOME_SETTINGS),
                    context.getString(R.string.error_no_home_settings),
                )
            },
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun TopBar(gaze: GazeState, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val now by rememberNow()
    val timeText = remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) }
    val dateText = remember(now) {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now)).replaceFirstChar { it.uppercase() }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = EDGE)) {
        Column {
            Text(timeText, style = MaterialTheme.typography.displaySmall.copy(shadow = TextShadow), fontWeight = FontWeight.SemiBold)
            Text(dateText, style = MaterialTheme.typography.titleMedium.copy(shadow = TextShadow), color = Color.White.copy(alpha = 0.9f))
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { context.startSafely(Intent(Settings.ACTION_WIFI_SETTINGS)) }, modifier = Modifier.gazeTarget(gaze)) {
                Text(stringResource(R.string.wifi))
            }
            Button(onClick = { context.startSafely(Intent(Settings.ACTION_SETTINGS)) }, modifier = Modifier.gazeTarget(gaze)) {
                Text(stringResource(R.string.system_settings))
            }
            Button(onClick = onOpenSettings, modifier = Modifier.gazeTarget(gaze)) {
                Text(stringResource(R.string.telly_settings))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, edge: Dp) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(shadow = TextShadow),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = edge, top = 8.dp),
    )
}

/** Se muestra mientras se cargan las apps la primera vez. */
@Composable
private fun LoadingIndicator() {
    val transition = rememberInfiniteTransition(label = "loading")
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) { index ->
                val dotAlpha by transition.animateFloat(
                    initialValue = 0.2f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 600),
                        repeatMode = RepeatMode.Reverse,
                        initialStartOffset = StartOffset(index * 200),
                    ),
                    label = "dot$index",
                )
                Box(
                    Modifier
                        .size(14.dp)
                        .alpha(dotAlpha)
                        .background(Color.White, CircleShape),
                )
            }
        }
    }
}

/** Hora actual, actualizada al inicio de cada minuto. */
@Composable
private fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(60_000 - value % 60_000)
    }
}
