package com.nemi.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PermissionScreen(
    runtimeOk: Boolean,
    packageName: String,
    onGrant: () -> Unit,
    onSkipAllFiles: () -> Unit
) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Column(
        Modifier.fillMaxSize().background(NemiColors.Bg).padding(64.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.Start
    ) {
        Text("Permita o acesso ao pendrive", color = NemiColors.Text, fontSize = 36.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(12.dp))
        Text(
            "A NEMI TV lê seus filmes e séries direto do pendrive USB, sem internet. " +
                    "Para listar as pastas e ler legendas (.srt) e capas, ela precisa de acesso aos arquivos.",
            color = NemiColors.Muted, fontSize = 18.sp, modifier = Modifier.widthIn(max = 720.dp)
        )
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            NemiButton("Conceder acesso", onGrant, Modifier.focusRequester(fr))
            if (runtimeOk) NemiButton("Continuar sem acesso total", onSkipAllFiles)
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "Se a tela de permissão não abrir neste aparelho, conceda pelo computador:\n" +
                    "adb shell appops set $packageName MANAGE_EXTERNAL_STORAGE allow",
            color = NemiColors.Muted, fontSize = 14.sp
        )
    }
}
