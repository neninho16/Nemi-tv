package com.nemi.tv

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.*
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.nemi.tv.data.ProgressStore
import java.io.File

class PlayerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PATHS = "paths"
        const val EXTRA_INDEX = "index"
    }

    private lateinit var player: ExoPlayer
    private lateinit var view: PlayerView
    private lateinit var store: ProgressStore
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() { saveProgress(); handler.postDelayed(this, 5_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        store = ProgressStore(this)
        val paths = intent.getStringArrayListExtra(EXTRA_PATHS).orEmpty()
        val start = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (paths.size - 1).coerceAtLeast(0))
        if (paths.isEmpty()) { finish(); return }

        player = ExoPlayer.Builder(this)
            .setRenderersFactory(DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setSeekBackIncrementMs(10_000)     // retroceder 10 s
            .setSeekForwardIncrementMs(10_000)  // avançar 10 s
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage("pt").build()
        player.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    old.mediaItem?.mediaId?.let { store.finish(it) }
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) player.currentMediaItem?.mediaId?.let { store.finish(it) }
            }
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(this@PlayerActivity, "Não foi possível reproduzir: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
            }
        })

        val resume = store.get(paths[start])?.takeIf { it.resumable }?.let { (it.pos - 3_000).coerceAtLeast(0) } ?: 0L
        player.setMediaItems(paths.map(::buildItem), start, resume)

        view = PlayerView(this).apply {
            this.player = this@PlayerActivity.player
            setShowSubtitleButton(true)                 // legendas e áudio (ícone de engrenagem)
            setShowNextButton(paths.size > 1)
            setShowPreviousButton(paths.size > 1)
            controllerShowTimeoutMs = 4_000
            keepScreenOn = true
            isFocusable = true
        }
        setContentView(view)
        view.requestFocus()
        player.prepare()
        player.playWhenReady = true
    }

    /** Monta o item com todas as legendas .srt externas que começam com o mesmo nome do vídeo. */
    private fun buildItem(path: String): MediaItem {
        val f = File(path)
        val base = f.nameWithoutExtension
        val subs = f.parentFile?.listFiles { x ->
            x.isFile && x.extension.equals("srt", true) && x.name.startsWith(base, ignoreCase = true)
        }.orEmpty().map { srt ->
            val tag = srt.nameWithoutExtension.removePrefix(base).trim('.', '_', '-', ' ')
            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(srt))
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                .setLanguage(tag.takeIf { it.length in 2..3 })
                .setLabel(tag.ifEmpty { "Externa" })
                .build()
        }
        return MediaItem.Builder()
            .setUri(Uri.fromFile(f))
            .setMediaId(path)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(base.replace('.', ' ').replace('_', ' ')).build())
            .setSubtitleConfigurations(subs)
            .build()
    }

    /** D-Pad com controles ocultos: ←/→ pula 10 s, OK pausa/continua. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && !view.isControllerFullyVisible) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND ->
                    { player.seekBack(); view.showController(); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ->
                    { player.seekForward(); view.showController(); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                    { if (player.isPlaying) player.pause() else player.play(); view.showController(); return true }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun saveProgress() {
        if (!::player.isInitialized) return
        val id = player.currentMediaItem?.mediaId ?: return
        val dur = player.duration
        if (dur == C.TIME_UNSET || dur <= 0) return
        store.save(id, player.currentPosition, dur)
    }

    override fun onStart() { super.onStart(); handler.postDelayed(ticker, 5_000) }
    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(ticker)
        saveProgress()
        if (::player.isInitialized) player.pause()
    }
    override fun onDestroy() {
        super.onDestroy()
        if (::player.isInitialized) player.release()
    }
}
