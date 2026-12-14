package com.nemi.tv.data

data class VideoFile(
    val path: String,
    val title: String,
    val series: String = "",
    val season: String = ""
)

data class SeriesGroup(val name: String, val episodes: List<VideoFile>)

data class ContinueItem(val video: VideoFile, val fraction: Float)

data class Library(
    val movies: List<VideoFile> = emptyList(),
    val series: List<SeriesGroup> = emptyList()
) {
    val isEmpty get() = movies.isEmpty() && series.isEmpty()
    fun allVideos() = movies + series.flatMap { it.episodes }

    /** Playlist (episódios da série, ou só o filme) e índice do vídeo escolhido. */
    fun playlistFor(v: VideoFile): Pair<List<VideoFile>, Int> {
        val s = series.firstOrNull { g -> g.episodes.any { it.path == v.path } }
        return if (s != null) s.episodes to s.episodes.indexOfFirst { it.path == v.path }
        else listOf(v) to 0
    }
}
