package com.omniflow.android.ui.feature.ledger

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import com.omniflow.core.data.local.LedgerCovers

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

internal fun LedgerCovers.save(bitmap: Bitmap): String = write { stream ->
    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)) { "封面写入失败" }
}
