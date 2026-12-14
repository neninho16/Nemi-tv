package com.nemi.tv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nemi.tv.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

class LibraryViewModel(app: Application) : AndroidViewModel(app) {

    enum class MediaTab {
        ALL,
        MOVIES,
        SERIES,
        TMDB
    }

    data class TmdbMovie(
        val id: Long,
        val title: String,
        val originalTitle: String,
        val year: String,
        val overview: String,
        val posterPath: String?,
        val rating: Double,
        val youtubeVideoId: String? = null,
        val youtubeTitle: String? = null
    ) {
        val posterUrl: String?
            get() = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
    }

    data class UiState(
        val loading: Boolean = true,
        val roots: List<String> = emptyList(),
        val library: Library = Library(),
        val continueWatching: List<ContinueItem> = emptyList(),
        val progress: Map<String, Float> = emptyMap(),
        val activeTab: MediaTab = MediaTab.ALL,
        val searchQuery: String = "",
        val movies: List<Any> = emptyList(),
        val series: List<Any> = emptyList(),
        val filteredItems: List<Any> = emptyList(),
        val tmdbMovies: List<TmdbMovie> = emptyList(),
        val tmdbLoading: Boolean = false,
        val tmdbError: String? = null,
        val youtubeMatches: Map<Long, Pair<String, String>> = emptyMap()
    )

    private val store = ProgressStore(app)
    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()
    private var job: Job? = null
    private var tmdbJob: Job? = null

    fun refresh(delayMs: Long = 0) {
        job?.cancel()
        job = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            _state.update { it.copy(loading = true) }
            val (roots, lib) = withContext(Dispatchers.IO) {
                val r = UsbScanner.findRoots(getApplication())
                r to UsbScanner.scan(r)
            }
            _state.value = build(_state.value, roots.map { it.path }, lib)
        }
    }

    /** Chamado no onResume: reescaneia só se o pendrive mudou; senão atualiza "Continuar Assistindo". */
    fun sync() {
        viewModelScope.launch {
            val roots = withContext(Dispatchers.IO) {
                UsbScanner.findRoots(getApplication()).map { it.path }
            }
            val s = _state.value
            if (s.loading || roots != s.roots) refresh()
            else _state.value = build(s, s.roots, s.library)
        }
    }

    fun selectTab(tab: MediaTab) {
        val current = _state.value
        val updated = current.copy(activeTab = tab)
        _state.value = updated.copy(filteredItems = computeFilteredItems(updated))
        if (tab == MediaTab.TMDB && current.tmdbMovies.isEmpty() && !current.tmdbLoading) {
            loadTmdbPopular()
        }
    }

    fun setSearchQuery(query: String) {
        val current = _state.value
        val updated = current.copy(searchQuery = query)
        _state.value = updated.copy(filteredItems = computeFilteredItems(updated))
        if (current.activeTab == MediaTab.TMDB) {
            searchTmdb(query)
        }
    }

    /**
     * Configure com sua chave da API do TMDb (v3 Bearer/api_key).
     * Ex.: LibraryViewModel.tmdbApiKey = "SUA_CHAVE_AQUI"
     */
    fun loadTmdbPopular(apiKey: String = tmdbApiKey) {
        if (apiKey.isBlank()) {
            _state.update {
                it.copy(
                    tmdbLoading = false,
                    tmdbError = "Configure a chave da API do TMDb para carregar os filmes."
                )
            }
            return
        }
        tmdbJob?.cancel()
        tmdbJob = viewModelScope.launch {
            _state.update { it.copy(tmdbLoading = true, tmdbError = null) }
            val result = withContext(Dispatchers.IO) {
                fetchTmdbJson("https://api.themoviedb.org/3/movie/popular?api_key=$apiKey&language=pt-BR&page=1")
            }
            applyTmdbResult(result)
        }
    }

    fun searchTmdb(rawQuery: String, apiKey: String = tmdbApiKey) {
        val q = rawQuery.trim()
        if (q.isEmpty()) {
            loadTmdbPopular(apiKey)
            return
        }
        if (apiKey.isBlank()) {
            _state.update {
                it.copy(
                    tmdbLoading = false,
                    tmdbError = "Configure a chave da API do TMDb para pesquisar."
                )
            }
            return
        }
        tmdbJob?.cancel()
        tmdbJob = viewModelScope.launch {
            delay(300)
            _state.update { it.copy(tmdbLoading = true, tmdbError = null) }
            val encoded = URLEncoder.encode(q, "UTF-8")
            val result = withContext(Dispatchers.IO) {
                fetchTmdbJson("https://api.themoviedb.org/3/search/movie?api_key=$apiKey&language=pt-BR&query=$encoded")
            }
            applyTmdbResult(result)
        }
    }

    /**
     * Busca um vídeo completo correspondente no YouTube usando título + ano do TMDb.
     * Requer uma chave da YouTube Data API v3 quando quiser busca direta por API.
     */
    fun linkMovieToYouTube(movie: TmdbMovie, youtubeApiKey: String = defaultYouTubeApiKey) {
        viewModelScope.launch {
            val match = withContext(Dispatchers.IO) {
                searchYouTubeCandidate(movie.title, movie.year, youtubeApiKey)
            }
            if (match != null) {
                val (videoId, videoTitle) = match
                _state.update { current ->
                    val updatedMatches = current.youtubeMatches + (movie.id to (videoId to videoTitle))
                    val updatedMovies = current.tmdbMovies.map { item ->
                        if (item.id == movie.id) {
                            item.copy(youtubeVideoId = videoId, youtubeTitle = videoTitle)
                        } else item
                    }
                    current.copy(youtubeMatches = updatedMatches, tmdbMovies = updatedMovies)
                }
            }
        }
    }

    private fun build(prev: UiState, roots: List<String>, lib: Library): UiState {
        val entries = store.all()
        val allVideos = lib.allVideos()
        val byPath = allVideos.associateBy { it.path }

        val cont = entries.filter { it.resumable }
            .sortedByDescending { it.ts }
            .mapNotNull { e -> byPath[e.path]?.let { ContinueItem(it, e.fraction) } }
            .take(20)

        val seriesList = allVideos.filter { isSeriesVideo(it) }
        val movieList = allVideos.filterNot { isSeriesVideo(it) }

        val nextState = prev.copy(
            loading = false,
            roots = roots,
            library = lib,
            continueWatching = cont,
            progress = entries.associate { it.path to it.fraction },
            movies = movieList,
            series = seriesList
        )
        return nextState.copy(filteredItems = computeFilteredItems(nextState))
    }

    private fun computeFilteredItems(s: UiState): List<Any> {
        val base = when (s.activeTab) {
            MediaTab.ALL -> s.library.allVideos()
            MediaTab.MOVIES -> s.movies
            MediaTab.SERIES -> s.series
            MediaTab.TMDB -> emptyList()
        }
        val query = s.searchQuery.trim().lowercase()
        if (query.isEmpty()) return base
        return base.filter { item ->
            extractLabel(item).lowercase().contains(query)
        }
    }

    private fun isSeriesVideo(item: Any): Boolean {
        val text = extractLabel(item).lowercase()
        val seriesRegex = Regex("""(s\d{1,2}\s*e\d{1,2}|\d{1,2}x\d{1,2}|temporada|season|epis[oó]dio|\bep\s*\d+)""")
        return seriesRegex.containsMatchIn(text)
    }

    private fun extractLabel(item: Any): String {
        return try {
            val clazz = item.javaClass
            val titleField = runCatching { clazz.getMethod("getTitle").invoke(item)?.toString() }.getOrNull()
            val nameField = runCatching { clazz.getMethod("getName").invoke(item)?.toString() }.getOrNull()
            val pathField = runCatching { clazz.getMethod("getPath").invoke(item)?.toString() }.getOrNull()
            listOfNotNull(titleField, nameField, pathField).joinToString(" ")
        } catch (_: Exception) {
            item.toString()
        }
    }

    private fun applyTmdbResult(jsonText: String?) {
        if (jsonText == null) {
            _state.update {
                it.copy(
                    tmdbLoading = false,
                    tmdbError = "Não foi possível consultar o TMDb agora."
                )
            }
            return
        }
        try {
            val root = JSONObject(jsonText)
            val results: JSONArray = root.optJSONArray("results") ?: JSONArray()
            val currentMatches = _state.value.youtubeMatches
            val parsed = buildList {
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optLong("id")
                    val title = obj.optString("title").ifBlank { obj.optString("name") }
                    val originalTitle = obj.optString("original_title")
                    val releaseDate = obj.optString("release_date")
                    val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
                    val overview = obj.optString("overview")
                    val posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                    val rating = obj.optDouble("vote_average", 0.0)
                    val matched = currentMatches[id]
                    add(
                        TmdbMovie(
                            id = id,
                            title = title,
                            originalTitle = originalTitle,
                            year = year,
                            overview = overview,
                            posterPath = posterPath,
                            rating = rating,
                            youtubeVideoId = matched?.first,
                            youtubeTitle = matched?.second
                        )
                    )
                }
            }
            _state.update {
                it.copy(
                    tmdbMovies = parsed,
                    tmdbLoading = false,
                    tmdbError = null
                )
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    tmdbLoading = false,
                    tmdbError = "Erro ao ler resposta do TMDb: ${e.message}"
                )
            }
        }
    }

    private fun fetchTmdbJson(urlString: String): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun searchYouTubeCandidate(
        title: String,
        year: String,
        apiKey: String
    ): Pair<String, String>? {
        if (apiKey.isBlank()) return null
        val query = "$title $year filme completo".trim()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val raw = fetchTmdbJson(
            "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=1&q=$encoded&key=$apiKey"
        ) ?: return null

        return try {
            val root = JSONObject(raw)
            val items = root.optJSONArray("items") ?: return null
            if (items.length() == 0) return null
            val first = items.optJSONObject(0) ?: return null
            val videoId = first.optJSONObject("id")?.optString("videoId").orEmpty()
            val snippet = first.optJSONObject("snippet")
            val videoTitle = snippet?.optString("title").orEmpty()
            if (videoId.isNotBlank()) videoId to videoTitle else null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        var tmdbApiKey: String = ""
        var defaultYouTubeApiKey: String = ""
    }
}