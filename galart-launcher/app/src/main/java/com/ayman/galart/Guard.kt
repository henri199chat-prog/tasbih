package com.ayman.galart

import android.app.Application
import java.io.File

/** A launcher that crashes again and again would lock him out of his phone. Two crashes within a minute: plain mode. */
class Guard(private val file: File, private val now: () -> Long = System::currentTimeMillis) {
    private fun read(): List<Long> = runCatching { file.readLines().mapNotNull { it.toLongOrNull() } }.getOrDefault(emptyList())

    fun crashed() { runCatching { file.writeText((read() + now()).takeLast(2).joinToString("\n")) } }

    /** stays so until he asks for the real one again ([clear]) */
    val plain: Boolean get() { val v = read(); return v.size >= 2 && v[1] - v[0] in 0..60_000 }

    fun clear() { file.delete() }
}

class App : Application() {
    lateinit var guard: Guard; private set
    val prefs by lazy { Prefs(this) }
    val apps by lazy { Apps(this) }

    override fun onCreate() {
        super.onCreate()
        guard = Guard(File(noBackupFilesDir, "crashes"))
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> guard.crashed(); before?.uncaughtException(t, e) }
    }
}
