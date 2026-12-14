package com.nemi.tv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nemi.tv.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class LibraryViewModel(app: Application) : AndroidViewModel(app) {

    data class UiState(
        val loading: Boolean = true,
        val roots: List<String> = emptyList(),
        val library: Library = Library(),
        val continueWatching: List<ContinueItem> = emptyList(),
        val progress: Map<String, Float> = emptyMap()
    )

    private val store = ProgressStore(app)
    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun refresh(delayMs: Long = 0) {
        job?.cancel()
        job = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            _state.update { it.copy(loading = true) }
            val (roots, lib) = withContext(Dispatchers.IO) {
                val r = UsbScanner.findRoots(getApplication())
                r to UsbScanner.scan(r)
            }
            _state.value = build(roots.map { it.path }, lib)
        }
    }

    /** Chamado no onResume: reescaneia só se o pendrive mudou; senão atualiza "Continuar Assistindo". */
    fun sync() {
        viewModelScope.launch {
            val roots = withContext(Dispatchers.IO) { UsbScanner.findRoots(getApplication()).map { it.path } }
            val s = _state.value
            if (s.loading || roots != s.roots) refresh()
            else _state.value = build(s.roots, s.library)
        }
    }

    private fun build(roots: List<String>, lib: Library): UiState {
        val entries = store.all()
        val byPath = lib.allVideos().associateBy { it.path }
        val cont = entries.filter { it.resumable }
            .sortedByDescending { it.ts }
            .mapNotNull { e -> byPath[e.path]?.let { ContinueItem(it, e.fraction) } }
            .take(20)
        return UiState(false, roots, lib, cont, entries.associate { it.path to it.fraction })
    }
}
