package com.nemi.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemi.tv.R
import com.nemi.tv.data.ThumbLoader

/** Borda de foco brilhante (gradiente ciano → roxo) + brilho. */
fun Modifier.focusGlow(focused: Boolean, shape: Shape): Modifier = this
    .shadow(if (focused) 18.dp else 0.dp, shape, ambientColor = NemiColors.Purple, spotColor = NemiColors.Cyan)
    .border(BorderStroke(3.dp, if (focused) NemiColors.Accent else SolidColor(Color.Transparent)), shape)
    .clip(shape)

@Composable
fun NemiButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .focusGlow(focused, shape)
            .background(if (focused) NemiColors.Accent else SolidColor(NemiColors.Surface))
            .padding(horizontal = 28.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            color = if (focused) NemiColors.Bg else NemiColors.Text)
    }
}

@Composable
fun Thumb(path: String, title: String, modifier: Modifier = Modifier.fillMaxSize()) {
    val img by produceState<ImageBitmap?>(null, path) { value = ThumbLoader.load(path) }
    Box(
        modifier.background(Brush.linearGradient(listOf(Color(0xFF1B2033), Color(0xFF241638)))),
        contentAlignment = Alignment.Center
    ) {
        val b = img
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(title.take(1).uppercase(), fontSize = 36.sp, fontWeight = FontWeight.Black, color = NemiColors.Muted)
    }
}

@Composable
fun PosterCard(
    title: String,
    subtitle: String?,
    thumbPath: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "focusScale")
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .width(248.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).focusGlow(focused, shape).background(NemiColors.Surface)) {
            Thumb(thumbPath, title)
            if (progress != null && progress > 0f) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color(0x99000000))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(NemiColors.Accent))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold, color = if (focused) NemiColors.Text else NemiColors.Muted)
        if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = NemiColors.Muted, maxLines = 1)
    }
}

@Composable
fun TopBar(status: String, onRefresh: () -> Unit, refreshFocus: FocusRequester) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(R.drawable.ic_nemi_logo), null, Modifier.size(46.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            "NEMI TV",
            style = TextStyle(
                brush = NemiColors.Accent, fontSize = 32.sp, fontWeight = FontWeight.Black,
                letterSpacing = 3.sp, fontFamily = FontFamily.SansSerif
            )
        )
        Spacer(Modifier.weight(1f))
        Text(status, color = NemiColors.Muted, fontSize = 15.sp, textAlign = TextAlign.End)
        Spacer(Modifier.width(20.dp))
        NemiButton("Atualizar", onRefresh, Modifier.focusRequester(refreshFocus))
    }
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = NemiColors.Text,
            modifier = Modifier.padding(horizontal = 48.dp))
        Spacer(Modifier.height(12.dp))
        content()
    }
}
