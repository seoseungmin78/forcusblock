package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Stores and decodes the user's custom Focus Home wallpaper image in app-private internal storage.
 * Uses Android's zero-permission Photo Picker URI as input, downsamples to prevent OOM,
 * and cleans up previous wallpaper files on replacement.
 */
object HomeWallpaperStorage {

    private const val WALLPAPER_DIR = "home_wallpapers"
    private const val MAX_EDGE_PX = 1600

    suspend fun importWallpaperFromUri(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.applicationContext.contentResolver
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(sourceUri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, boundsOpts)
                } ?: return@runCatching null

                val srcW = boundsOpts.outWidth
                val srcH = boundsOpts.outHeight
                if (srcW <= 0 || srcH <= 0) return@runCatching null

                var sampleSize = 1
                while ((srcW / sampleSize) > MAX_EDGE_PX || (srcH / sampleSize) > MAX_EDGE_PX) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bitmap = resolver.openInputStream(sourceUri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: return@runCatching null

                val dir = File(context.applicationContext.filesDir, WALLPAPER_DIR).apply { mkdirs() }
                // Clean old wallpapers so internal storage never grows unbounded
                dir.listFiles()?.forEach { old -> runCatching { old.delete() } }

                val outFile = File(dir, "home_wallpaper_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                }
                bitmap.recycle()
                outFile.absolutePath
            }.getOrNull()
        }

    suspend fun loadWallpaperBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        runCatching {
            val file = File(path)
            if (!file.exists() || !file.isFile) return@runCatching null
            BitmapFactory.decodeFile(file.absolutePath)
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
