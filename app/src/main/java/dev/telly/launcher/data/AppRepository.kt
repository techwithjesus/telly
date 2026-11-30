package dev.telly.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Una app instalada que se puede lanzar, con su banner (apps de TV) o su icono. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val banner: ImageBitmap?,
    val icon: ImageBitmap,
    val launchIntent: Intent,
    val isTvApp: Boolean,
    val isSystem: Boolean,
)

class AppRepository(private val context: Context) {

    private val pm = context.packageManager
    private val mutex = Mutex()

    /** Caché por paquete: (lastUpdateTime, app). Evita volver a rasterizar banners en cada recarga. */
    private val cache = HashMap<String, Pair<Long, InstalledApp>>()

    suspend fun load(): List<InstalledApp> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val result = LinkedHashMap<String, InstalledApp>()
            // Primero las apps de TV (tienen banner); luego el resto de apps lanzables.
            for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
                val query = Intent(Intent.ACTION_MAIN).addCategory(category)
                for (info in pm.queryIntentActivities(query, 0)) {
                    val pkg = info.activityInfo.packageName
                    if (pkg == context.packageName || pkg in result) continue
                    val app = runCatching { cachedOrBuild(info, category) }.getOrNull() ?: continue
                    result[pkg] = app
                }
            }
            cache.keys.retainAll(result.keys)
            result.values.sortedBy { it.label.lowercase() }
        }
    }

    private fun cachedOrBuild(info: ResolveInfo, category: String): InstalledApp {
        val pkg = info.activityInfo.packageName
        val updated = runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(0L)
        cache[pkg]?.let { (time, app) -> if (time == updated) return app }
        return build(info, category).also { cache[pkg] = updated to it }
    }

    private fun build(info: ResolveInfo, category: String): InstalledApp {
        val activity = info.activityInfo
        val isTv = category == Intent.CATEGORY_LEANBACK_LAUNCHER
        val banner = if (isTv) {
            (activity.loadBanner(pm) ?: activity.applicationInfo.loadBanner(pm))
                ?.toBitmap(BANNER_WIDTH, BANNER_HEIGHT)
                ?.asImageBitmap()
        } else {
            null
        }
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(category)
            .setClassName(activity.packageName, activity.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return InstalledApp(
            packageName = activity.packageName,
            label = info.loadLabel(pm).toString(),
            banner = banner,
            icon = info.loadIcon(pm).toBitmap(ICON_SIZE, ICON_SIZE).asImageBitmap(),
            launchIntent = intent,
            isTvApp = isTv,
            isSystem = activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        )
    }

    /** Paquetes que se declaran pantalla de inicio (otros launchers). */
    suspend fun homePackages(): Set<String> = withContext(Dispatchers.IO) {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(query, 0).map { it.activityInfo.packageName }.toSet()
    }

    private companion object {
        const val BANNER_WIDTH = 480
        const val BANNER_HEIGHT = 270
        const val ICON_SIZE = 160
    }
}
