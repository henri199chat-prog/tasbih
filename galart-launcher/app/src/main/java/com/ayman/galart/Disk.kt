package com.ayman.galart

import android.graphics.Bitmap
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/**
 * Pictures baked once, kept as plain pixels: reading one is a copy, no decoding. One folder per state of the world
 * ([stamp]: screen, version, picture); when the state is another, so is the folder, and the old one goes.
 */
class Disk(private val root: File, private val stamp: String) {
    private val dir = File(root, stamp)
    private val fresh = ArrayList<Pair<String, Bitmap>>()

    fun keep(name: String, bake: () -> Bitmap): Bitmap = read(name) ?: bake().also { synchronized(fresh) { fresh.add(name to it) } }

    private fun read(name: String): Bitmap? = runCatching {
        val f = File(dir, name)
        if (!f.exists()) return null
        RandomAccessFile(f, "r").use { r ->
            val m = r.channel.map(FileChannel.MapMode.READ_ONLY, 0, r.length())
            val w = m.int; val h = m.int
            if (w <= 0 || h <= 0 || r.length() != 8L + 4L * w * h) return null
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(m) }
        }
    }.getOrNull()

    /** writes what was baked, after it is on the screen */
    fun flush() {
        val v = synchronized(fresh) { fresh.toList().also { fresh.clear() } }
        runCatching {
            dir.mkdirs()
            for ((n, b) in v) {
                val t = File(dir, "$n.tmp")
                RandomAccessFile(t, "rw").use { r ->
                    val size = 8L + 4L * b.width * b.height
                    r.setLength(size)
                    val m = r.channel.map(FileChannel.MapMode.READ_WRITE, 0, size)
                    m.putInt(b.width); m.putInt(b.height); b.copyPixelsToBuffer(m); m.force()
                }
                t.renameTo(File(dir, n))
            }
            root.listFiles()?.forEach { if (it.name != stamp) it.deleteRecursively() }
        }
    }

    companion object {
        /** false in tests: there is no GPU */
        var gpu = true
        /** the picture where the GPU has it at once; what cannot go there stays */
        fun up(b: Bitmap): Bitmap = if (!gpu) b else runCatching { b.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: b
    }
}
