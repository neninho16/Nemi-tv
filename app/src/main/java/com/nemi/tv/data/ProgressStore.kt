package com.nemi.tv.data

import android.content.Context
import java.io.File

class ProgressStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nemi_progress", Context.MODE_PRIVATE)

    data class Entry(val path: String, val pos: Long, val dur: Long, val ts: Long) {
        val fraction get() = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val resumable get() = pos > 5_000 && fraction < 0.95f
    }

    fun save(path: String, pos: Long, dur: Long) {
        if (dur <= 0 || pos < 0) return
        if (pos >= dur * 0.95) { finish(path); return }
        sp.edit().putString(path, "$pos|$dur|${System.currentTimeMillis()}").apply()
    }

    fun finish(path: String) = sp.edit().remove(path).apply()

    fun get(path: String): Entry? = parse(path, sp.getString(path, null))

    fun all(): List<Entry> =
        sp.all.mapNotNull { (k, v) -> parse(k, v as? String) }.filter { File(it.path).exists() }

    private fun parse(path: String, raw: String?): Entry? {
        val p = raw?.split("|") ?: return null
        if (p.size != 3) return null
        return Entry(path, p[0].toLongOrNull() ?: return null, p[1].toLongOrNull() ?: return null,
            p[2].toLongOrNull() ?: 0L)
    }
}