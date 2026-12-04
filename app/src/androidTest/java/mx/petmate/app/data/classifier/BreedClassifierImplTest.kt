package mx.petmate.app.data.classifier

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import mx.petmate.app.core.coroutines.DefaultDispatcherProvider
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.ClassificationResult
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El modelo incluido carga y corre en el dispositivo (spec 018, T-004). No mide precision (T-009). */
class BreedClassifierImplTest {

    @Test
    fun elModeloCargaYClasificaUnaImagen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val model = ModelAvailability(context)
        val bytes = ByteArrayOutputStream().also {
            Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()

        val result = BreedClassifierImpl(context, model, DefaultDispatcherProvider())
            .classify(PetImage(bytes), null)

        assertTrue(model.isReady())
        assertNotEquals(ClassificationResult.ModelUnavailable, result)
    }
}
