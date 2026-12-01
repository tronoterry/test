package com.huntertraffic.cams.data

import android.content.Context

class Favourites(context: Context) {
    private val prefs = context.getSharedPreferences("favourites", Context.MODE_PRIVATE)

    fun load(): Set<String> = prefs.getStringSet("cams", emptySet())?.toSet() ?: emptySet()

    fun save(ids: Set<String>) {
        prefs.edit().putStringSet("cams", ids).apply()
    }
}
