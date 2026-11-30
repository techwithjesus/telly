package dev.telly.launcher.data

import android.content.Context
import org.json.JSONObject

/** Preferencias del usuario: favoritos (ordenados), apps ocultas, nombres propios y fondo. */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("telly", Context.MODE_PRIVATE)

    var favorites: List<String>
        get() = sp.getString(KEY_FAVORITES, "").orEmpty().split('\n').filter { it.isNotBlank() }
        set(value) = sp.edit().putString(KEY_FAVORITES, value.joinToString("\n")).apply()

    var hidden: Set<String>
        get() = sp.getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()
        set(value) = sp.edit().putStringSet(KEY_HIDDEN, value).apply()

    var renames: Map<String, String>
        get() {
            val json = JSONObject(sp.getString(KEY_RENAMES, "{}") ?: "{}")
            return json.keys().asSequence().associateWith { json.getString(it) }
        }
        set(value) = sp.edit().putString(KEY_RENAMES, JSONObject(value).toString()).apply()

    var wallpaper: String
        get() = sp.getString(KEY_WALLPAPER, DEFAULT_WALLPAPER) ?: DEFAULT_WALLPAPER
        set(value) = sp.edit().putString(KEY_WALLPAPER, value).apply()

    /** Si ya se rellenaron los favoritos iniciales en el primer arranque. */
    var seeded: Boolean
        get() = sp.getBoolean(KEY_SEEDED, false)
        set(value) = sp.edit().putBoolean(KEY_SEEDED, value).apply()

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_HIDDEN = "hidden"
        const val KEY_RENAMES = "renames"
        const val KEY_WALLPAPER = "wallpaper"
        const val KEY_SEEDED = "seeded"
        const val DEFAULT_WALLPAPER = "midnight"
    }
}
