package com.gaoshiqi.camera.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.gaoshiqi.camera.ComparisonPhotoResult
import com.gaoshiqi.camera.viewmodel.PhotoItem
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 照片管理器
 * 负责照片的存储、读取和删除
 */
class PhotoManager(private val context: Context) {

    companion object {
        private const val PHOTO_DIR = "camera_photos"
        private const val PHOTO_PREFIX = "IMG_"
        private const val PHOTO_EXTENSION = ".jpg"
        private const val DATE_FORMAT = "yyyyMMdd_HHmmss"
        private const val CLEANUP_INTERVAL_MS = 60 * 60 * 1000L
        private const val STAGING_MAX_AGE_MS = 24 * CLEANUP_INTERVAL_MS

        // 仅在 ComparisonPhotoWriter.whenIdle 的独占锁内访问，跨 PhotoManager 实例限频。
        private var lastCleanupDir: File? = null
        private var lastCleanupElapsedMs = 0L

        internal fun isSingleRegularFile(mode: Int, linkCount: Long): Boolean =
            OsConstants.S_ISREG(mode) && linkCount == 1L
    }

    private val photoDir: File by lazy {
        File(context.filesDir, PHOTO_DIR).apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    /**
     * 创建新照片文件
     * @param suffix 可选的文件名后缀，如 "_original" 或 "_comparison"
     */
    fun createPhotoFile(suffix: String = ""): File {
        val timestamp = SimpleDateFormat(DATE_FORMAT, Locale.getDefault()).format(Date())
        val fileName = "$PHOTO_PREFIX$timestamp$suffix$PHOTO_EXTENSION"
        return File(photoDir, fileName)
    }

    /** 调用方在 Dispatchers.IO 上保存，失败或取消时向调用方抛出异常。 */
    internal suspend fun saveComparison(composed: Bitmap, original: Bitmap): ComparisonPhotoResult {
        cleanStaleTemps()
        return ComparisonPhotoWriter(photoDir).save(composed, original)
    }

    internal fun cleanStaleTemps(
        nowMs: Long = System.currentTimeMillis(),
        elapsedMs: Long = SystemClock.elapsedRealtime()
    ) = ComparisonPhotoWriter.whenIdle {
        val dir = photoDir
        if (nowMs <= STAGING_MAX_AGE_MS || elapsedMs < 0L) return@whenIdle
        if (dir == lastCleanupDir && elapsedMs - lastCleanupElapsedMs < CLEANUP_INTERVAL_MS) return@whenIdle
        lastCleanupDir = dir
        lastCleanupElapsedMs = elapsedMs

        // 不跟随目录或子项的符号链接。lstat 在 API 24 仅精确到秒，边界秒留待下次。
        val names = cleanupOrNull {
            if (OsConstants.S_ISDIR(Os.lstat(dir.path).st_mode)) dir.list() else null
        } ?: return@whenIdle
        val cutoffSeconds = (nowMs - STAGING_MAX_AGE_MS) / 1000L
        for (name in names) {
            if (!name.endsWith(".tmp") || !ComparisonPhotoWriter.isStagingName(name)) continue
            cleanupOrNull {
                val path = File(dir, name).path
                val stat = Os.lstat(path)
                if (isSingleRegularFile(stat.st_mode, stat.st_nlink) && stat.st_mtime in 1L until cutoffSeconds) {
                    Os.remove(path)
                }
            }
        }
    }

    // 清理失败不阻断其他条目、相册读取或新照片保存，下一轮再试。
    private inline fun <T> cleanupOrNull(block: () -> T): T? = try {
        block()
    } catch (_: ErrnoException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun listPhotoFiles(): Array<File> {
        cleanStaleTemps()
        return synchronized(ComparisonPhotoWriter.publicationLock) {
            photoDir.listFiles { file ->
                file.isFile && file.name.endsWith(PHOTO_EXTENSION)
            } ?: emptyArray()
        }
    }

    /**
     * 获取所有照片，按时间倒序排列
     */
    fun getAllPhotos(): List<PhotoItem> {
        return listPhotoFiles()
            .sortedByDescending { it.lastModified() }
            .map { file ->
                PhotoItem(
                    uri = file.absolutePath,
                    timestamp = file.lastModified(),
                    fileName = file.name
                )
            }
    }

    /**
     * 获取最新的照片
     */
    fun getLatestPhoto(): PhotoItem? {
        return getAllPhotos().firstOrNull()
    }

    /**
     * 删除照片
     */
    fun deletePhoto(uri: String): Boolean {
        val file = File(uri)
        return if (file.exists() && file.parentFile?.absolutePath == photoDir.absolutePath) {
            file.delete()
        } else {
            false
        }
    }

    /**
     * 获取照片数量
     */
    fun getPhotoCount(): Int = listPhotoFiles().size

    /**
     * 清空所有照片
     */
    fun clearAllPhotos(): Boolean {
        val files = photoDir.listFiles() ?: return true
        return files.all { it.delete() }
    }

    /**
     * 保存照片到系统相册
     *
     * @param photoPath 照片文件路径
     * @return 保存结果，成功返回 Result.success(uri)，失败返回 Result.failure(exception)
     */
    fun saveToSystemGallery(photoPath: String): Result<String> {
        val sourceFile = File(photoPath)
        if (!sourceFile.exists()) {
            return Result.failure(IllegalArgumentException("Photo file not found: $photoPath"))
        }

        return try {
            val fileName = sourceFile.name
            val mimeType = "image/jpeg"

            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
                put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Android 10+ 使用 Scoped Storage
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OtakuMap")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val insertedUri = resolver.insert(collection, contentValues)
                ?: return Result.failure(IllegalStateException("Failed to create MediaStore entry"))

            // 复制文件内容
            resolver.openOutputStream(insertedUri)?.use { outputStream ->
                FileInputStream(sourceFile).use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            } ?: return Result.failure(IllegalStateException("Failed to open output stream"))

            // Android 10+ 标记为非挂起状态
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(insertedUri, contentValues, null, null)
            }

            Result.success(insertedUri.toString())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
