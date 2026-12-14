package com.nemi.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemi.tv.LibraryViewModel.MediaTab
import com.nemi.tv.LibraryViewModel.TmdbMovie
import com.nemi.tv.LibraryViewModel.UiState
import com.nemi.tv.data.SeriesGroup
import com.nemi.tv.data.VideoFile

@Composable
fun HomeScreen(
    state: UiState,
    onPlay: (List<VideoFile>, Int) -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (MediaTab) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onLinkYouTube: (TmdbMovie) -> Unit = {},
    onPlayYouTube: (String, String) -> Unit = { _, _ -> }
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

    LaunchedEffect(state.loading, lib.isEmpty, state.activeTab) {
        runCatching {
            if (state.activeTab != MediaTab.TMDB) {
                if (lib.isEmpty) {
                    if (!state.loading) refreshFocus.requestFocus()
                } else {
                    heroFocus.requestFocus()
                }
            }
        }
    }

    val status = when {
        state.activeTab == MediaTab.TMDB -> "Catálogo TMDb + YouTube"
        state.loading -> "Procurando pendrive…"
        state.roots.isEmpty() -> "Nenhum pendrive conectado"
        else -> "${lib.allVideos().size} vídeos no pendrive"
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(NemiColors.Bg)
    ) {
        TopBar(status, onRefresh, refreshFocus)

        // Barra de abas + barra de pesquisa
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaTab.entries.forEach { tab ->
                val selected = state.activeTab == tab
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) NemiColors.Cyan else NemiColors.Bg.copy(alpha = 0.7f))
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) NemiColors.Bg else NemiColors.Text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = if (state.activeTab == MediaTab.TMDB) "Pesquisar filme no TMDb…" else "Pesquisar título…",
                        color = NemiColors.Muted,
                        fontSize = 15.sp
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = NemiColors.Text,
                    unfocusedTextColor = NemiColors.Text,
                    focusedBorderColor = NemiColors.Cyan,
                    unfocusedBorderColor = NemiColors.Muted.copy(alpha = 0.4f),
                    cursorColor = NemiColors.Cyan
                ),
                modifier = Modifier.weight(1f)
            )
        }

        if (state.activeTab == MediaTab.TMDB) {
            TmdbCatalogSection(
                state = state,
                onLinkYouTube = onLinkYouTube,
                onPlayYouTube = onPlayYouTube
            )
            return@Column
        }

        if (lib.isEmpty) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (state.loading) "Procurando vídeos…"
                    else "Nenhum vídeo encontrado.\nConecte um pendrive com as pastas Filmes e Series e selecione Atualizar.",
                    color = NemiColors.Muted,
                    fontSize = 20.sp
                )
            }
            return@Column
        }

        val cont = state.continueWatching
        val featured = cont.firstOrNull()?.video
            ?: state.filteredMovies.firstOrNull()
            ?: state.filteredSeries.firstOrNull()?.episodes?.firstOrNull()
            ?: lib.movies.firstOrNull()
            ?: lib.series.first().episodes.first()

        LazyColumn(
            contentPadding = PaddingValues(top = 8.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            if (state.activeTab == MediaTab.ALL && state.searchQuery.isBlank()) {
                item {
                    Hero(
                        video = featured,
                        resume = cont.isNotEmpty(),
                        focus = heroFocus,
                        onPlay = {
                            val (l, i) = lib.playlistFor(featured)
                            onPlay(l, i)
                        }
                    )
                }
                if (cont.isNotEmpty()) {
                    item {
                        Section("Continuar Assistindo") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 48.dp),
                                horizontalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                items(cont, key = { it.video.path }) { c ->
                                    PosterCard(
                                        c.video.title,
                                        c.video.series.ifEmpty { null },
                                        c.video.path,
                                        onClick = {
                                            val (l, i) = lib.playlistFor(c.video)
                                            onPlay(l, i)
                                        },
                                        progress = c.fraction
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if ((state.activeTab == MediaTab.ALL || state.activeTab == MediaTab.MOVIES) && state.filteredMovies.isNotEmpty()) {
                item {
                    Section(if (state.searchQuery.isBlank()) "Filmes" else "Filmes (${state.filteredMovies.size})") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 48.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            items(state.filteredMovies, key = { it.path }) { m ->
                                PosterCard(
                                    m.title,
                                    null,
                                    m.path,
                                    onClick = { onPlay(listOf(m), 0) },
                                    progress = state.progress[m.path]
                                )
                            }
                        }
                    }
                }
            }

            if ((state.activeTab == MediaTab.ALL || state.activeTab == MediaTab.SERIES) && state.filteredSeries.isNotEmpty()) {
                item {
                    Section(if (state.searchQuery.isBlank()) "Séries" else "Séries (${state.filteredSeries.size})") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 48.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            items(state.filteredSeries, key = { it.name }) { s ->
                                PosterCard(
                                    s.name,
                                    "${s.episodes.size} episódios",
                                    s.episodes.first().path,
                                    onClick = { openSeries = s }
                                )
                            }
                        }
                    }
                }
            }

            if (state.searchQuery.isNotBlank() && state.filteredMovies.isEmpty() && state.filteredSeries.isEmpty()) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum resultado local para \"${state.searchQuery}\".",
                            color = NemiColors.Muted,
                            fontSize = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TmdbCatalogSection(
    state: UiState,
    onLinkYouTube: (TmdbMovie) -> Unit,
    onPlayYouTube: (String, String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.tmdbLoading) {
            Text("Carregando catálogo do TMDb…", color = NemiColors.Muted, fontSize = 18.sp)
        }
        state.tmdbError?.let { err ->
            Text(err, color = NemiColors.Cyan, fontSize = 16.sp)
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(state.tmdbMovies, key = { it.id }) { movie ->
                val matchedId = movie.youtubeVideoId
                val matchedTitle = movie.youtubeTitle
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NemiColors.Text.copy(alpha = 0.06f))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(
                            text = if (movie.year.isNotBlank()) "${movie.title} (${movie.year})" else movie.title,
                            color = NemiColors.Text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (movie.overview.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = movie.overview,
                                color = NemiColors.Muted,
                                fontSize = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (matchedTitle != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "YouTube encontrado: $matchedTitle",
                                color = NemiColors.Cyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NemiButton(
                            if (state.linkingMovieId == movie.id) "Buscando…" else "Buscar YouTube",
                            { onLinkYouTube(movie) }
                        )
                        if (matchedId != null) {
                            NemiButton(
                                "Abrir no YouTube",
                                { onPlayYouTube(matchedId, matchedTitle ?: movie.title) }
                            )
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
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(
                        NemiColors.Bg.copy(alpha = 0.95f),
                        NemiColors.Bg.copy(alpha = 0.55f),
                        Color.Transparent
                    )
                )
            )
        )
        Column(Modifier.align(Alignment.CenterStart).padding(40.dp).fillMaxWidth(0.6f)) {
            Text(
                if (resume) "Continue de onde parou" else "Em destaque",
                color = NemiColors.Cyan,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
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
            Text(
                series.name,
                color = NemiColors.Text,
                fontSize = 40.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 48.dp)
            )
            Text(
                "Voltar: botão Back do controle",
                color = NemiColors.Muted,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 48.dp)
            )
        }
        items(seasons.size) { idx ->
            val (season, eps) = seasons[idx]
            Section(season) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(eps.size, key = { eps[it].path }) { i ->
                        val ep = eps[i]
                        PosterCard(
                            ep.title,
                            null,
                            ep.path,
                            onClick = { onPlay(series.episodes, series.episodes.indexOf(ep)) },
                            modifier = if (idx == 0 && i == 0) Modifier.focusRequester(first) else Modifier,
                            progress = state.progress[ep.path]
                        )
                    }
                }
            }
        }
    }
}