package com.ayman.galart

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

data class Settings(
    /** null = never chosen yet */
    val slots: List<String>? = null,
    val columns: Int = 4,
    val mono: Boolean = true,
    val effects: Power.Level = Power.Level.FULL,
    val haptics: Boolean = true,
    /** when his picture was chosen; 0 = none, the black sun is there instead */
    val picture: Long = 0,
    val zoom: Float = 1f, val cx: Float = 0.5f, val cy: Float = 0.5f,
)

private val Context.store: DataStore<Preferences> by preferencesDataStore("settings", ReplaceFileCorruptionHandler { emptyPreferences() })

class Prefs(private val c: Context) {
    private object K {
        val slots = stringPreferencesKey("slots"); val columns = intPreferencesKey("columns"); val mono = booleanPreferencesKey("mono")
        val effects = stringPreferencesKey("effects"); val haptics = booleanPreferencesKey("haptics"); val picture = longPreferencesKey("picture")
        val zoom = floatPreferencesKey("zoom"); val cx = floatPreferencesKey("cx"); val cy = floatPreferencesKey("cy")
    }

    val flow: Flow<Settings> = c.store.data.map { p ->
        Settings(
            p[K.slots]?.let { Slots.parse(it) }, (p[K.columns] ?: 4).coerceIn(4, 5), p[K.mono] ?: true,
            Power.Level.entries.firstOrNull { it.name == p[K.effects] } ?: Power.Level.FULL, p[K.haptics] ?: true,
            p[K.picture] ?: 0, p[K.zoom] ?: 1f, p[K.cx] ?: 0.5f, p[K.cy] ?: 0.5f,
        )
    }.distinctUntilChanged()

    suspend fun slots(change: (List<String>) -> List<String>) { c.store.edit { it[K.slots] = Slots.text(change(Slots.parse(it[K.slots]))) } }
    suspend fun columns(n: Int) { c.store.edit { it[K.columns] = n } }
    suspend fun mono(on: Boolean) { c.store.edit { it[K.mono] = on } }
    suspend fun effects(l: Power.Level) { c.store.edit { it[K.effects] = l.name } }
    suspend fun haptics(on: Boolean) { c.store.edit { it[K.haptics] = on } }
    suspend fun noPicture() { c.store.edit { it[K.picture] = 0 }; file(c).delete() }

    /** the new picture ([draft]) becomes the one in use, seen as he placed it */
    suspend fun picture(zoom: Float, cx: Float, cy: Float) {
        if (draft(c).exists()) { file(c).delete(); draft(c).renameTo(file(c)) }
        c.store.edit { it[K.picture] = System.currentTimeMillis(); it[K.zoom] = zoom; it[K.cx] = cx; it[K.cy] = cy }
    }

    companion object {
        fun file(c: Context) = File(c.filesDir, "picture")
        fun draft(c: Context) = File(c.cacheDir, "picture.new")

        /** a copy of what he chose: the original may be moved or deleted */
        fun copy(c: Context, from: Uri): Boolean = runCatching {
            c.contentResolver.openInputStream(from)!!.use { i -> draft(c).outputStream().use { i.copyTo(it) } }
            true
        }.getOrDefault(false)

        /** opened no larger than [most] pixels on its longer side */
        fun open(f: File, most: Int) = runCatching {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(f)) { d, info, _ ->
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val k = most.toFloat() / maxOf(info.size.width, info.size.height)
                if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            }
        }.getOrNull()
    }
}
