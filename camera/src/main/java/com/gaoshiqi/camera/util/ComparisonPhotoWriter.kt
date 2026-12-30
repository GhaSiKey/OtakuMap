package com.gaoshiqi.camera.util

import android.graphics.Bitmap
import com.gaoshiqi.camera.ComparisonPhotoResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.coroutines.CoroutineContext

/** 由调用方在 IO 线程保存；不接管 Bitmap，失败后仍可用同一对图片重试。 */
internal class ComparisonPhotoWriter(
    private val directory: File,
    private val compress: (Bitmap, OutputStream) -> Boolean = { bitmap, stream ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
    },
    private val rename: (File, File) -> Boolean = File::renameTo
) {
    companion object {
        // 所有 PhotoManager 共享，只锁定发布和相册文件列表快照，不锁压缩过程。
        val publicationLock = Any()

        private const val STAGING_PREFIX = ".comparison-"
        private val tempName = Regex("""IMG_([0-9]{8}_[0-9]{6})_(0|[1-9][0-9]{0,18})\.tmp""")
        private val stagingLock = ReentrantReadWriteLock()

        // 压缩可并行；只要还有写入（含发布和回滚），本次清理就直接跳过。
        fun whenIdle(cleanup: () -> Unit) {
            val lock = stagingLock.writeLock()
            if (!lock.tryLock()) return
            try {
                cleanup()
            } finally {
                lock.unlock()
            }
        }

        fun isStagingName(name: String): Boolean {
            // 兼容旧版无专用前缀的 createTempFile：时间戳 + 非负 Long 的十进制表示。
            val match = tempName.matchEntire(name.removePrefix(STAGING_PREFIX)) ?: return false
            if (match.groupValues[2].toLongOrNull() == null) return false
            val format = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply {
                isLenient = false
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            return format.parse(match.groupValues[1], java.text.ParsePosition(0)) != null
        }
    }

    suspend fun save(composed: Bitmap, original: Bitmap): ComparisonPhotoResult {
        val context = currentCoroutineContext()
        return stagingLock.read { savePair(composed, original, context) }
    }

    private fun savePair(composed: Bitmap, original: Bitmap, context: CoroutineContext): ComparisonPhotoResult {
        context.ensureActive()
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Cannot create photo directory")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return withRollback { pending ->
            fun stage(bitmap: Bitmap): File {
                context.ensureActive()
                val temp = File.createTempFile("${STAGING_PREFIX}IMG_${timestamp}_", ".tmp", directory)
                pending.add(temp)
                val success = temp.outputStream().use { compress(bitmap, it) }
                context.ensureActive()
                if (!success || temp.length() == 0L) throw IOException("JPEG compression failed")
                return temp
            }

            val composedTemp = stage(composed)
            val originalTemp = stage(original)
            // 复用首个临时文件的唯一标识，同一秒内多次保存也能区分各组。
            val base = composedTemp.nameWithoutExtension.removePrefix(STAGING_PREFIX)
            synchronized(publicationLock) {
                withRollback { published ->
                    fun publish(temp: File, suffix: String): String {
                        context.ensureActive()
                        val target = File(directory, "${base}_$suffix.jpg")
                        // renameTo 可能覆盖目标，先独占创建；未取得所有权的路径绝不回滚。
                        if (!target.createNewFile()) throw IOException("Photo already exists: ${target.name}")
                        published.add(target)
                        if (!rename(temp, target)) throw IOException("Failed to publish ${target.name}")
                        pending.remove(temp)
                        return target.absolutePath
                    }

                    val result = ComparisonPhotoResult(
                        composedPhotoPath = publish(composedTemp, "comparison"),
                        originalPhotoPath = publish(originalTemp, "original")
                    )
                    context.ensureActive()
                    result
                }
            }
        }
    }

    private inline fun <T> withRollback(block: (MutableList<File>) -> T): T {
        val owned = mutableListOf<File>()
        try {
            return block(owned)
        } catch (failure: Throwable) {
            for (file in owned) {
                try {
                    if (!file.delete() && file.exists()) {
                        failure.addSuppressed(IOException("Failed to remove ${file.name}"))
                    }
                } catch (cleanupFailure: SecurityException) {
                    failure.addSuppressed(cleanupFailure)
                }
            }
            throw failure
        }
    }
}
