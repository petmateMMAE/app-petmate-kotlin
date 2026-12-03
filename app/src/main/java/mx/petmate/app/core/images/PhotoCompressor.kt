package mx.petmate.app.core.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private const val MAX_SIDE = 1600
private const val FIRST_QUALITY = 85
private const val MIN_QUALITY = 35
private const val QUALITY_STEP = 10

/** La imagen de [uri] como JPEG derecho y de no mas de [maxBytes]; null si no se puede leer o no cabe. */
suspend fun readPhotoAsJpeg(context: Context, uri: Uri, maxBytes: Int, dispatcher: CoroutineDispatcher): ByteArray? =
    withContext(dispatcher) {
        runCatching {
            val source = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(source, 0, source.size, options) ?: return@runCatching null
            val upright = rotate(decoded, source)
            generateSequence(FIRST_QUALITY) { it - QUALITY_STEP }
                .takeWhile { it >= MIN_QUALITY }
                .map { quality ->
                    ByteArrayOutputStream().also {
                        upright.compress(Bitmap.CompressFormat.JPEG, quality, it)
                    }.toByteArray()
                }
                .firstOrNull { it.size <= maxBytes }
        }.getOrNull()
    }

/** Las fotos de camara suelen venir acostadas, con el giro anotado en EXIF, que se pierde al recomprimir. */
private fun rotate(bitmap: Bitmap, source: ByteArray): Bitmap {
    val orientation = ExifInterface(ByteArrayInputStream(source))
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
