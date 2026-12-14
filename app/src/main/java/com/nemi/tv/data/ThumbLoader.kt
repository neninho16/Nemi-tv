package com.nemi.tv.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/** Miniatura: imagem .jpg/.png com o mesmo nome do vídeo; senão, um frame do próprio vídeo. */
object ThumbLoader {
    private const val WIDTH = 480
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val gate = Semaphore(2)

    suspend fun load(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        cache.get(path)?.let { return@withContext it.asImageBitmap() }
        gate.withPermit {
            val bmp = runCatching { sidecar(path) }.getOrNull()
                ?: runCatching { frame(path) }.getOrNull()
            bmp?.also { cache.put(path, it) }?.asImageBitmap()
        }
    }

    private fun sidecar(path: String): Bitmap? {
        val f = File(path)
        val base = f.nameWithoutExtension
        val img = listOf("jpg", "jpeg", "png", "JPG", "JPEG", "PNG")
            .map { File(f.parentFile, "$base.$it") }.firstOrNull { it.exists() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(img.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= WIDTH) sample *= 2
        return BitmapFactory.decodeFile(img.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun frame(path: String): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(path)
            val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val atUs = if (durMs > 0) durMs * 100 else 5_000_000L // ~10% do vídeo
            val f = r.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: r.getFrameAtTime(-1) ?: return null
            return Bitmap.createScaledBitmap(f, WIDTH, (f.height * WIDTH / f.width.toFloat()).toInt().coerceAtLeast(1), true)
        } finally {
            runCatching { r.release() }
        }
    }
}
