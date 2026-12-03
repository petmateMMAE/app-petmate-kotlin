package mx.petmate.app.data.classifier

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import org.tensorflow.lite.Interpreter

/**
 * El modelo que va dentro de la app (spec 018, T-004, D-05). Se carga una sola vez; si falta el archivo o la
 * libreria nativa no abre en este telefono, [interpreter] es nulo y la funcion se oculta sin error.
 */
@Singleton
class ModelAvailability @Inject constructor(@ApplicationContext private val context: Context) {

    /** Bloquea al cargar: se llama desde un dispatcher de fondo. */
    val interpreter: Interpreter? by lazy {
        runCatching {
            val bytes = context.assets.open(MODEL_ASSET).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
            buffer.rewind()
            Interpreter(buffer)
        }.getOrNull()
    }

    fun isReady(): Boolean = interpreter != null

    private companion object {
        const val MODEL_ASSET = "ml/efficientnet_lite0_int8.tflite"
    }
}
