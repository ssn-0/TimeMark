package com.ssn.timemark.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 本地图片处理：把用户选中的封面图 / 随笔照片压缩后保存到 App 私有目录，不申请额外存储权限。
 */
object ImageStore {

    private const val COVER_DIR = "covers"
    private const val NOTE_DIR = "notes"
    private const val MAX_EDGE = 1600
    private const val JPEG_QUALITY = 86

    /** 导入封面图：EXIF 修正 + 最长边 1600 + JPEG 压缩 */
    suspend fun importCover(context: Context, uri: Uri): String? =
        importImage(context, uri, COVER_DIR, "cover", MAX_EDGE, JPEG_QUALITY)

    /** 导入随笔照片：同样走压缩存储，文件放在 filesDir/notes/ 下 */
    suspend fun importNotePhoto(context: Context, uri: Uri): String? =
        importImage(context, uri, NOTE_DIR, "note", MAX_EDGE, 84)

    private suspend fun importImage(
        context: Context,
        uri: Uri,
        dirName: String,
        prefix: String,
        maxEdge: Int,
        quality: Int,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver

            // 1. 只读取尺寸，计算采样率，避免大图 OOM
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxEdge && bounds.outHeight / (sample * 2) >= maxEdge) {
                sample *= 2
            }

            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@runCatching null

            // 2. 修正拍照方向
            val orientation = runCatching {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val rotated = applyOrientation(decoded, orientation)
            if (rotated !== decoded) decoded.recycle()

            // 3. 限制最长边并压缩为 JPEG
            val scale = maxEdge.toFloat() / max(rotated.width, rotated.height)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * scale).roundToInt().coerceAtLeast(1),
                    (rotated.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                rotated
            }
            if (scaled !== rotated) rotated.recycle()

            val dir = File(context.filesDir, dirName).apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            if (scaled !== rotated) scaled.recycle()
            file.absolutePath
        }.getOrNull()
    }

    /** 读取本地图片（备用：列表缩略图与全屏预览共用） */
    suspend fun loadCover(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val options = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(path, options)?.asImageBitmap()
        }.getOrNull()
    }

    /** 删除节点时顺带清理它名下的本地图片；preset 资源与目录外路径会被跳过 */
    fun deleteLocalImages(context: Context, paths: List<String?>) {
        val root = context.filesDir.canonicalPath + File.separator
        val allowed = listOf(
            File(context.filesDir, COVER_DIR).canonicalPath + File.separator,
            File(context.filesDir, NOTE_DIR).canonicalPath + File.separator,
        )
        paths.filterNotNull()
            .filter { it.isNotBlank() && !it.startsWith("preset:") }
            .forEach { path ->
                runCatching {
                    val file = File(path)
                    val canonical = file.canonicalPath
                    if (canonical.startsWith(root) && allowed.any { canonical.startsWith(it) }) {
                        file.delete()
                    }
                }
            }
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
