package com.nemi.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemi.tv.LibraryViewModel.UiState
import com.nemi.tv.data.SeriesGroup
import com.nemi.tv.data.VideoFile

@Composable
fun HomeScreen(
    state: UiState,
    onPlay: (List<VideoFile>, Int) -> Unit,
    onRefresh: () -> Unit
) {
    var openSeries by remember { mutableStateOf<SeriesGroup?>(null) }
    val refreshFocus = remember { FocusRequester() }
    val heroFocus = remember { FocusRequester() }
    val lib = state.library

    val current = openSeries
    if (current != null) {
        BackHandler { openSeries = null }
        SeriesScreen(current, state, onPlay)
        return
    }

    LaunchedEffect(state.loading, lib.isEmpty) {
        runCatching { if (lib.isEmpty) { if (!state.loading) refreshFocus.requestFocus() } else heroFocus.requestFocus() }
    }

    val status = when {
        state.loading -> "Procurando pendrive…"
        state.roots.isEmpty() -> "Nenhum pendrive conectado"
        else -> "${lib.allVideos().size} vídeos no pendrive"
    }

    Column(Modifier.fillMaxSize().background(NemiColors.Bg)) {
        TopBar(status, onRefresh, refreshFocus)

        if (lib.isEmpty) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (state.loading) "Procurando vídeos…"
                    else "Nenhum vídeo encontrado.\nConecte um pendrive com as pastas Filmes e Series e selecione Atualizar.",
                    color = NemiColors.Muted, fontSize = 20.sp
                )
            }
            return@Column
        }

        val cont = state.continueWatching
        val featured = cont.firstOrNull()?.video ?: lib.movies.firstOrNull() ?: lib.series.first().episodes.first()

        LazyColumn(
            contentPadding = PaddingValues(bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            item {
                Hero(
                    video = featured,
                    resume = cont.isNotEmpty(),
                    focus = heroFocus,
                    onPlay = { val (l, i) = lib.playlistFor(featured); onPlay(l, i) }
                )
            }
            if (cont.isNotEmpty()) item {
                Section("Continuar Assistindo") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        items(cont, key = { it.video.path }) { c ->
                            PosterCard(c.video.title, c.video.series.ifEmpty { null }, c.video.path,
                                onClick = { val (l, i) = lib.playlistFor(c.video); onPlay(l, i) },
                                progress = c.fraction)
                        }
                    }
                }
            }
            if (lib.movies.isNotEmpty()) item {
                Section("Filmes") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        items(lib.movies, key = { it.path }) { m ->
                            PosterCard(m.title, null, m.path, onClick = { onPlay(listOf(m), 0) },
                                progress = state.progress[m.path])
                        }
                    }
                }
            }
            if (lib.series.isNotEmpty()) item {
                Section("Séries") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        items(lib.series, key = { it.name }) { s ->
                            PosterCard(s.name, "${s.episodes.size} episódios", s.episodes.first().path,
                                onClick = { openSeries = s })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(video: VideoFile, resume: Boolean, focus: FocusRequester, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.padding(horizontal = 48.dp).fillMaxWidth().height(300.dp).clip(shape)
    ) {
        Thumb(video.path, video.title)
        Box(Modifier.fillMaxSize().background(
            Brush.horizontalGradient(listOf(NemiColors.Bg.copy(alpha = 0.95f), NemiColors.Bg.copy(alpha = 0.55f), Color.Transparent))))
        Column(Modifier.align(Alignment.CenterStart).padding(40.dp).fillMaxWidth(0.6f)) {
            Text(if (resume) "Continue de onde parou" else "Em destaque",
                color = NemiColors.Cyan, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(video.title, color = NemiColors.Text, fontSize = 38.sp, fontWeight = FontWeight.Black, maxLines = 2)
            if (video.series.isNotEmpty()) Text(video.series, color = NemiColors.Muted, fontSize = 18.sp)
            Spacer(Modifier.height(20.dp))
            NemiButton(if (resume) "Continuar" else "Assistir", onPlay, Modifier.focusRequester(focus))
        }
    }
}

@Composable
private fun SeriesScreen(series: SeriesGroup, state: UiState, onPlay: (List<VideoFile>, Int) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    val seasons = series.episodes.groupBy { it.season }.toList()

    LazyColumn(
        Modifier.fillMaxSize().background(NemiColors.Bg),
        contentPadding = PaddingValues(top = 36.dp, bottom = 56.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Text(series.name, color = NemiColors.Text, fontSize = 40.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 48.dp))
            Text("Voltar: botão Back do controle", color = NemiColors.Muted, fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 48.dp))
        }
        items(seasons.size) { idx ->
            val (season, eps) = seasons[idx]
            Section(season) {
                LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(eps.size, key = { eps[it].path }) { i ->
                        val ep = eps[i]
                        PosterCard(ep.title, null, ep.path,
                            onClick = { onPlay(series.episodes, series.episodes.indexOf(ep)) },
                            modifier = if (idx == 0 && i == 0) Modifier.focusRequester(first) else Modifier,
                            progress = state.progress[ep.path])
                    }
                }
            }
        }
    }
}
