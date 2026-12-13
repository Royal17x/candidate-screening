package com.example.aicodescreening.presentation.screens

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun prepareAvatarPhoto(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
    val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth < 1 || bounds.outHeight < 1) throw IOException("Не удалось открыть изображение.")
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Не удалось открыть изображение.")
    }

    val size = 192
    val side = minOf(source.width, source.height)
    val x = (source.width - side) / 2
    val y = (source.height - side) / 2
    val avatar = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    try {
        Canvas(avatar).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, Rect(x, y, x + side, y + side), Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val jpeg = ByteArrayOutputStream()
        for (quality in listOf(85, 70, 55)) {
            jpeg.reset()
            if (avatar.compress(Bitmap.CompressFormat.JPEG, quality, jpeg) && jpeg.size() in 1..32_768) {
                return@withContext Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP)
            }
        }
        throw IOException("Не удалось уменьшить фотографию.")
    } finally {
        avatar.recycle()
        source.recycle()
    }
}

private fun sampleSize(width: Int, height: Int): Int {
    val longest = maxOf(width, height)
    var sample = 1
    while (longest / sample > 768) sample *= 2
    return sample
}
