package mx.petmate.app.data.classifier

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mx.petmate.app.R
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.domain.classifier.BreedClassifier
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.ClassificationResult
import mx.petmate.app.domain.model.PetSpecies
import org.tensorflow.lite.Interpreter

/** Clasificador de raza con TensorFlow Lite, todo dentro del telefono (spec 018, T-004, D-02). */
@Singleton
class BreedClassifierImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val model: ModelAvailability,
    private val dispatchers: DispatcherProvider
) : BreedClassifier {

    // El interprete no admite dos inferencias a la vez.
    private val mutex = Mutex()

    override suspend fun classify(image: PetImage, species: PetSpecies?): ClassificationResult =
        withContext(dispatchers.default) {
            mutex.withLock {
                val interpreter = model.interpreter ?: return@withLock ClassificationResult.ModelUnavailable
                runCatching { infer(interpreter, image, species) }.getOrDefault(ClassificationResult.NotIdentified)
            }
        }

    private fun infer(interpreter: Interpreter, image: PetImage, species: PetSpecies?): ClassificationResult {
        val bitmap = decode(image.encoded) ?: return ClassificationResult.NotIdentified
        val output = interpreter.getOutputTensor(0)
        val scores = ByteBuffer.allocateDirect(output.numBytes()).order(ByteOrder.nativeOrder())
        interpreter.run(input(interpreter, bitmap), scores)
        val quantization = output.quantizationParams()
        val names = context.resources.getStringArray(R.array.breed_model_names).toList()
        val found = BreedOutputs.breeds(names, species) { index ->
            ((scores.get(index).toInt() and BYTE_MASK) - quantization.zeroPoint) * quantization.scale
        }
        return if (found.isEmpty()) ClassificationResult.NotIdentified else ClassificationResult.Suggestions(found)
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = (minOf(bounds.outWidth, bounds.outHeight) / SIDE).coerceAtLeast(1)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /** Recorte cuadrado al centro, escalado al lado del modelo, en RGB. */
    private fun input(interpreter: Interpreter, bitmap: Bitmap): ByteBuffer {
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val pixels = IntArray(SIDE * SIDE)
        Bitmap.createScaledBitmap(square, SIDE, SIDE, true).getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE)
        val tensor = interpreter.getInputTensor(0)
        val quantization = tensor.quantizationParams()
        val buffer = ByteBuffer.allocateDirect(tensor.numBytes()).order(ByteOrder.nativeOrder())
        pixels.forEach { pixel ->
            intArrayOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)).forEach {
                buffer.put(BreedOutputs.quantize(it, quantization.scale, quantization.zeroPoint))
            }
        }
        buffer.rewind()
        return buffer
    }

    private companion object {
        const val SIDE = 224
        const val BYTE_MASK = 0xFF
    }
}
