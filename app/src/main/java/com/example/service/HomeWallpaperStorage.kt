package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Stores and decodes the user's custom Focus Home wallpaper image in app-private internal storage.
 * Uses Android's zero-permission Photo Picker URI as input, decodes in a single pass via
 * ImageDecoder on API 28+ (natively supporting EXIF orientation, HEIC/HEIF, WebP, 10-bit HDR,
 * and software allocation for reliable JPEG export), with a single-read ByteArray fallback
 * for API 24-27.
 */
object HomeWallpaperStorage {

    private const val WALLPAPER_DIR = "home_wallpapers"
    private const val MAX_EDGE_PX = 1600

    suspend fun importWallpaperFromUri(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val decoded = decodeBitmapSafely(appContext, sourceUri) ?: return@runCatching null

                val dir = File(appContext.filesDir, WALLPAPER_DIR).apply { mkdirs() }
                val outFile = File(dir, "home_wallpaper_${System.currentTimeMillis()}.jpg")
                val writeSuccess = try {
                    FileOutputStream(outFile).use { fos ->
                        decoded.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                    }
                } finally {
                    if (!decoded.isRecycled) {
                        decoded.recycle()
                    }
                }

                if (!writeSuccess || !outFile.exists() || outFile.length() <= 0L) {
                    runCatching { outFile.delete() }
                    return@runCatching null
                }

                // Clean older wallpaper files only after the new file is safely written
                dir.listFiles()?.forEach { existing ->
                    if (existing.absolutePath != outFile.absolutePath) {
                        runCatching { existing.delete() }
                    }
                }
                outFile.absolutePath
            }.getOrNull()
        }

    private fun decodeBitmapSafely(context: Context, sourceUri: Uri): Bitmap? {
        val resolver = context.contentResolver

        // Primary path (API 28+): single-pass ImageDecoder handles HEIC, EXIF rotation, HDR -> ARGB_8888
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val viaImageDecoder = runCatching {
                val source = ImageDecoder.createSource(resolver, sourceUri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val longest = max(srcW, srcH)
                    if (longest > MAX_EDGE_PX && srcW > 0 && srcH > 0) {
                        val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                        val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.getOrNull()
            if (viaImageDecoder != null) {
                return viaImageDecoder
            }
        }

        // Fallback path: read URI bytes ONCE (safe even for one-shot Photo Picker streams)
        val rawBytes = resolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: return null
        if (rawBytes.isEmpty()) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while ((srcW / sampleSize) > MAX_EDGE_PX || (srcH / sampleSize) > MAX_EDGE_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
    }

    suspend fun loadWallpaperBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        runCatching {
            val file = File(path)
            if (!file.exists() || !file.isFile || file.length() <= 0L) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    suspend fun deleteWallpaper(context: Context, path: String) = withContext(Dispatchers.IO) {
        runCatching {
            if (path.isNotBlank()) {
                File(path).delete()
            }
            val dir = File(context.applicationContext.filesDir, WALLPAPER_DIR)
            dir.listFiles()?.forEach { it.delete() }
        }
    }
}
