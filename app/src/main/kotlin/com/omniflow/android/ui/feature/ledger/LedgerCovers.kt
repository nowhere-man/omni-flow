package com.omniflow.android.ui.feature.ledger

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import com.omniflow.core.domain.model.LedgerCoverSpec
import java.io.File

private fun sampleSize(width: Int, height: Int): Int =
    Integer.highestOneBit((maxOf(width, height) / 1080).coerceAtLeast(1))

internal fun decodeLedgerCover(context: Context, uri: Uri): Bitmap? = runCatching {
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    } ?: return null

    // 3:4 居中裁剪
    val targetRatio = 3f / 4f
    val currentRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
    val (cropW, cropH) = if (currentRatio > targetRatio) {
        Pair((bitmap.height * targetRatio).toInt(), bitmap.height)
    } else {
        Pair(bitmap.width, (bitmap.width / targetRatio).toInt())
    }
    val startX = (bitmap.width - cropW) / 2
    val startY = (bitmap.height - cropH) / 2
    val cropped = Bitmap.createBitmap(bitmap, startX, startY, cropW, cropH)

    // 降采样: 最长边 <= 720px
    val maxDim = maxOf(cropW, cropH)
    if (maxDim > 720) {
        val scale = 720f / maxDim
        cropped.scale((cropW * scale).toInt(), (cropH * scale).toInt(), true)
    } else {
        cropped
    }
}.getOrNull()

internal class LedgerCovers(private val directory: File) {
    private var known: Set<String>? = null

    // 首次加载时检查中断保存留下的图片，之后只比较已提交的封面引用（包括恢复备份）。
    fun reconcile(keys: Set<String>) {
        val previous = known ?: directory.list().orEmpty().map { LedgerCoverSpec.Custom(it).encode() }.toSet()
        (previous - keys).forEach(::delete)
        known = keys
    }

    fun save(bitmap: Bitmap): String {
        directory.mkdirs()
        val file = File.createTempFile("cover_", ".jpg", directory)
        try {
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) { "封面写入失败" } }
            return LedgerCoverSpec.Custom(file.name).encode()
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    fun delete(key: String) {
        val spec = LedgerCoverSpec.parse(key) as? LedgerCoverSpec.Custom ?: return
        File(directory, spec.fileName).delete()
    }
}
