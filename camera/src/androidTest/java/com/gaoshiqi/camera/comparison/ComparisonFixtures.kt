package com.gaoshiqi.camera.comparison

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TemporaryFolder
import java.io.File

/** Asymmetric, synthetic JPEGs only. No external storage or camera permission is required. */
internal class ComparisonFixtures {
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    val folder = TemporaryFolder(File(context.cacheDir, "comparison-fixtures").apply { mkdirs() })

    fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fixtures", file)

    fun jpeg(width: Int = 160, height: Int = 96, orientation: Int? = null): File {
        val file = folder.newFile()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint()
            listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW).forEachIndexed { index, color ->
                paint.color = color
                val left = (index % 2) * width / 2f
                val top = (index / 2) * height / 2f
                canvas.drawRect(left, top, left + width / 2f, top + height / 2f, paint)
            }
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it)) }
        } finally {
            bitmap.recycle()
        }
        if (orientation != null) {
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
        return file
    }
}
