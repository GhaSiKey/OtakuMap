package com.gaoshiqi.camera.comparison

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.IOException

/** Size bounds apply to both axes, including after EXIF rotation. Never give Compose a pooled bitmap. */
internal class ComparisonImages(context: Context) {
    private val requests = Glide.with(context.applicationContext)

    suspend fun reference(url: String, retry: Boolean = false): Bitmap =
        load(url, 1280, 1280, cache = !retry)

    suspend fun cover(url: String): Bitmap = load(url, 240, 320, cache = true)

    // The picker only grants temporary access. Do not cache a copy of the user's selection in Glide.
    suspend fun gallery(uri: Uri): Bitmap = load(uri, 1920, 1920, cache = false)

    private suspend fun load(model: Any, width: Int, height: Int, cache: Boolean): Bitmap =
        runInterruptible(Dispatchers.IO) {
            // Glide applies the eight EXIF orientations during decoding. centerInside bounds the
            // longer edge without cropping the original or upscaling small thumbnails.
            val target = requests.asBitmap()
                .load(model)
                .disallowHardwareConfig()
                .centerInside()
                .skipMemoryCache(!cache)
                .diskCacheStrategy(if (cache) DiskCacheStrategy.DATA else DiskCacheStrategy.NONE)
                .submit(width, height)
            try {
                val decoded = target.get()
                if (decoded.width > width || decoded.height > height) throw IOException("Oversized bitmap")
                // A cleared Glide target may immediately return its resource to the pool. Only
                // the independent, bounded software copy can outlive this request.
                decoded.copy(Bitmap.Config.ARGB_8888, false) ?: throw IOException("Cannot copy bitmap")
            } finally {
                requests.clear(target)
            }
        }
}
