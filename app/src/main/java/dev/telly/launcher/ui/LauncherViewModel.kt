package dev.telly.launcher.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.telly.launcher.data.AppRepository
import dev.telly.launcher.data.InstalledApp
import dev.telly.launcher.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Una app tal y como se muestra en la pantalla de inicio (con el nombre que eligió el usuario). */
data class HomeApp(
    val packageName: String,
    val label: String,
    val originalLabel: String,
    val banner: ImageBitmap?,
    val icon: ImageBitmap,
    val launchIntent: Intent,
    val isFavorite: Boolean,
)

data class UiState(
    val loading: Boolean = true,
    val favorites: List<HomeApp> = emptyList(),
    val apps: List<HomeApp> = emptyList(),
    val hiddenApps: List<HomeApp> = emptyList(),
    val wallpaperId: String = Wallpapers.DEFAULT_ID,
    val hasCustomWallpaper: Boolean = false,
    val hasGazePack: Boolean = false,
)

class LauncherViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repository = AppRepository(app)
    private val prefs = Prefs(app)
    private var installed: List<InstalledApp> = emptyList()

    private val _state = MutableStateFlow(UiState(wallpaperId = prefs.wallpaper))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _wallpaperImage = MutableStateFlow<ImageBitmap?>(null)
    val wallpaperImage: StateFlow<ImageBitmap?> = _wallpaperImage.asStateFlow()

    /** Ruta donde se guarda (o se copia por adb) la imagen de fondo personalizada. */
    val customWallpaperFile: File
        get() = File(app.getExternalFilesDir(null) ?: app.filesDir, "wallpaper.jpg")

    private val _gazePack = MutableStateFlow<GazePack?>(null)
    val gazePack: StateFlow<GazePack?> = _gazePack.asStateFlow()

    /** Carpeta con la imagen en capas del fondo de mirada personalizado. */
    private val gazePackDir: File
        get() = File(app.getExternalFilesDir(null) ?: app.filesDir, "gaze")
    private val hasGazePack: Boolean
        get() = File(gazePackDir, GazePack.CONFIG).exists()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(app, packageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        refresh()
        loadWallpaper()
    }

    override fun onCleared() {
        app.unregisterReceiver(packageReceiver)
    }

    fun onResume() {
        refresh()
        loadWallpaper()
    }

    fun refresh() {
        viewModelScope.launch {
            installed = repository.load()
            seedFavoritesOnFirstRun()
            publish()
        }
    }

    fun toggleFavorite(pkg: String) {
        val favorites = prefs.favorites
        prefs.favorites = if (pkg in favorites) favorites - pkg else favorites + pkg
        publish()
    }

    fun moveFavorite(pkg: String, delta: Int) {
        val favorites = prefs.favorites.toMutableList()
        val from = favorites.indexOf(pkg)
        val to = from + delta
        if (from < 0 || to !in favorites.indices) return
        favorites.add(to, favorites.removeAt(from))
        prefs.favorites = favorites
        publish()
    }

    fun setHidden(pkg: String, hidden: Boolean) {
        prefs.hidden = if (hidden) prefs.hidden + pkg else prefs.hidden - pkg
        if (hidden) prefs.favorites = prefs.favorites - pkg
        publish()
    }

    /** `name` nulo o vacío restaura el nombre original. */
    fun rename(pkg: String, name: String?) {
        val renames = prefs.renames.toMutableMap()
        if (name.isNullOrBlank()) renames.remove(pkg) else renames[pkg] = name.trim()
        prefs.renames = renames
        publish()
    }

    fun setWallpaper(id: String) {
        prefs.wallpaper = id
        publish()
        loadWallpaper()
    }

    fun setCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)!!.use { input ->
                        customWallpaperFile.outputStream().use { input.copyTo(it) }
                    }
                }.isSuccess
            }
            if (ok) setWallpaper(Wallpapers.CUSTOM_ID)
        }
    }

    /**
     * Primer arranque: favoritos = apps populares instaladas y, después, las apps de TV que
     * instaló el usuario (sin apps del sistema ni otros launchers).
     */
    private suspend fun seedFavoritesOnFirstRun() {
        if (prefs.seeded || installed.isEmpty()) return
        val installedIds = installed.map { it.packageName }.toSet()
        val launchers = repository.homePackages()
        val popular = POPULAR_APPS.filter { it in installedIds }
        val userTvApps = installed
            .filter { it.isTvApp && !it.isSystem && it.packageName !in launchers }
            .map { it.packageName }
        prefs.favorites = (popular + userTvApps).distinct().take(MAX_SEEDED_FAVORITES)
        prefs.seeded = true
    }

    private companion object {
        const val MAX_SEEDED_FAVORITES = 6

        val POPULAR_APPS = listOf(
            "com.google.android.youtube.tv",
            "com.netflix.ninja",
            "com.amazon.amazonvideo.livingroom",
            "com.disney.disneyplus",
            "com.wbd.stream",
            "com.hbo.hbonow",
            "com.apple.atve.androidtv.appletv",
            "com.spotify.tv.android",
            "com.plexapp.android",
            "org.xbmc.kodi",
            "tv.twitch.android.app",
            "com.crunchyroll.crunchyroid",
        )
    }

    private fun publish() {
        val renames = prefs.renames
        val hidden = prefs.hidden
        val favoriteIds = prefs.favorites
        val all = installed.map {
            HomeApp(
                packageName = it.packageName,
                label = renames[it.packageName] ?: it.label,
                originalLabel = it.label,
                banner = it.banner,
                icon = it.icon,
                launchIntent = it.launchIntent,
                isFavorite = it.packageName in favoriteIds,
            )
        }
        val byPackage = all.associateBy { it.packageName }
        _state.value = UiState(
            loading = false,
            favorites = favoriteIds.mapNotNull { byPackage[it] },
            apps = all.filter { it.packageName !in hidden }.sortedBy { it.label.lowercase() },
            hiddenApps = all.filter { it.packageName in hidden },
            wallpaperId = prefs.wallpaper,
            hasCustomWallpaper = customWallpaperFile.exists(),
            hasGazePack = hasGazePack,
        )
    }

    private fun loadWallpaper() {
        viewModelScope.launch {
            val file = customWallpaperFile
            _wallpaperImage.value = if (prefs.wallpaper == Wallpapers.CUSTOM_ID && file.exists()) {
                withContext(Dispatchers.IO) { decodeSampled(file) }
            } else {
                null
            }
            _gazePack.value = if (prefs.wallpaper == Wallpapers.GAZE_PACK_ID && hasGazePack) {
                _gazePack.value ?: withContext(Dispatchers.IO) { GazePack.load(gazePackDir) }
            } else {
                null
            }
            _state.value = _state.value.copy(hasCustomWallpaper = file.exists(), hasGazePack = hasGazePack)
        }
    }

    /** Decodifica la imagen reducida a ~1920x1080 para no gastar memoria de más. */
    private fun decodeSampled(file: File): ImageBitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1920 && bounds.outHeight / (sample * 2) >= 1080) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.asImageBitmap()
    }.getOrNull()
}
