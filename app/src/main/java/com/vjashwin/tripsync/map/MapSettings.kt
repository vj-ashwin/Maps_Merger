package com.vjashwin.tripsync.map

import android.content.Context
import com.vjashwin.tripsync.BuildConfig

enum class MapType(val google: Boolean, val satellite: Boolean) {
    STANDARD(google = false, satellite = false),
    SATELLITE(google = false, satellite = true),
    GOOGLE(google = true, satellite = false),
    GOOGLE_SATELLITE(google = true, satellite = true),
    ;

    companion object {
        /** Google's map needs a key, which is optional in this project. */
        val available: List<MapType>
            get() = entries.filter { BuildConfig.HAS_GOOGLE_MAPS || !it.google }
    }
}

/** Remembers the map type chosen on this phone. */
class MapSettings(context: Context) {
    private val prefs = context.getSharedPreferences("map", Context.MODE_PRIVATE)

    var type: MapType
        get() = MapType.available.firstOrNull { it.name == prefs.getString(KEY_TYPE, null) }
            ?: MapType.STANDARD
        set(value) = prefs.edit().putString(KEY_TYPE, value.name).apply()

    private companion object {
        const val KEY_TYPE = "type"
    }
}
