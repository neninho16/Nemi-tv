package com.nemi.tv.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import java.io.File
import java.text.Normalizer

object UsbScanner {
    private val EXT = setOf("mp4", "mkv", "avi", "mov")
    private val SKIP = setOf("android", "lost.dir", "system volume information")
    private val MOVIE_DIRS = setOf("filmes", "filme", "movies")
    private val SERIES_DIRS = setOf("series", "serie", "seriados", "tvshows")

    private fun norm(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    /** Detecta pendrives / OTG montados (volumes removíveis). */
    fun findRoots(ctx: Context): List<File> {
        val roots = linkedSetOf<File>()
        val sm = ctx.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        if (Build.VERSION.SDK_INT >= 30) {
            sm.storageVolumes.forEach { v ->
                if (!v.isPrimary && v.isRemovable && v.state == Environment.MEDIA_MOUNTED) {
                    v.directory?.let { roots.add(it) }
                }
            }
        }
        // Fallback: /storage/<UUID> (funciona em quase todos os boxes/projetores)
        File("/storage").listFiles()?.forEach { f ->
            if (f.isDirectory && f.name != "emulated" && f.name != "self" && f.canRead()) roots.add(f)
        }
        return roots.toList()
    }

    private fun isVideo(f: File) =
        f.isFile && !f.name.startsWith(".") && f.extension.lowercase() in EXT

    private fun videos(dir: File): Sequence<File> =
        dir.walkTopDown()
            .onEnter { it == dir || (!it.name.startsWith(".") && norm(it.name) !in SKIP) }
            .filter(::isVideo)

    private fun clean(s: String) = s.replace('.', ' ').replace('_', ' ').trim()
    private fun title(f: File) = clean(f.nameWithoutExtension)

    fun scan(roots: List<File>): Library {
        val movies = mutableListOf<VideoFile>()
        val series = linkedMapOf<String, MutableList<VideoFile>>()

        for (root in roots) {
            val dirs = root.listFiles()?.filter { it.isDirectory }.orEmpty()
            val mDirs = dirs.filter { norm(it.name) in MOVIE_DIRS }
            val sDirs = dirs.filter { norm(it.name) in SERIES_DIRS }

            if (mDirs.isEmpty() && sDirs.isEmpty()) {
                // Sem /Filmes nem /Series: varre a raiz inteira
                videos(root).forEach { movies += VideoFile(it.path, title(it)) }
                continue
            }
            mDirs.forEach { d -> videos(d).forEach { movies += VideoFile(it.path, title(it)) } }
            sDirs.forEach { d ->
                videos(d).forEach { f ->
                    val parts = f.relativeTo(d).invariantSeparatorsPath.split("/")
                    val name = if (parts.size > 1) clean(parts[0]) else "Outros"
                    val season = if (parts.size > 2) clean(parts[1]) else "Episódios"
                    series.getOrPut(name) { mutableListOf() } += VideoFile(f.path, title(f), name, season)
                }
            }
        }
        return Library(
            movies = movies.sortedWith { a, b -> naturalCompare(a.title, b.title) },
            series = series.map { (n, eps) ->
                SeriesGroup(n, eps.sortedWith { a, b -> naturalCompare(a.path, b.path) })
            }.sortedWith { a, b -> naturalCompare(a.name, b.name) }
        )
    }

    private fun naturalCompare(a: String, b: String): Int {
        val re = Regex("\\d+|\\D+")
        val pa = re.findAll(a.lowercase()).map { it.value }.toList()
        val pb = re.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(pa.size, pb.size)) {
            val x = pa[i]; val y = pb[i]
            val nx = x.toLongOrNull(); val ny = y.toLongOrNull()
            val c = if (nx != null && ny != null) nx.compareTo(ny) else x.compareTo(y)
            if (c != 0) return c
        }
        return pa.size - pb.size
    }
}
