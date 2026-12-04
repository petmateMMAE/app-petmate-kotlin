package mx.petmate.app.data.classifier

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import mx.petmate.app.core.coroutines.DefaultDispatcherProvider
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.ClassificationResult
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Precision y tiempo del modelo con fotos etiquetadas de Wikimedia Commons, 4 por raza (spec 018, T-009).
 * Es una muestra pequena y sin curar: mide, no certifica.
 */
class BreedAccuracyTest {

    private val labels = mapOf(
        "Golden_retriever" to "Golden retriever",
        "Labrador_retriever" to "Labrador retriever",
        "Pastor_aleman" to "Pastor alemán",
        "Beagle" to "Beagle",
        "Chihuahua" to "Chihuahua",
        "Pug" to "Pug",
        "Boxer" to "Bóxer",
        "Husky_siberiano" to "Husky siberiano",
        "Pomerania" to "Pomerania",
        "Rottweiler" to "Rottweiler",
        "Doberman" to "Dóberman",
        "Dalmata" to "Dálmata",
        "Bulldog_frances" to "Bulldog francés",
        "Yorkshire_terrier" to "Yorkshire terrier",
        "Persa" to "Persa",
        "Siames" to "Siamés"
    )

    @Test
    fun la_raza_correcta_sale_entre_las_tres_primeras_en_la_mayoria_y_rapido() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val model = ModelAvailability(instrumentation.targetContext)
        val classifier = BreedClassifierImpl(instrumentation.targetContext, model, DefaultDispatcherProvider())
        val assets = instrumentation.context.assets
        val files = assets.list("breeds").orEmpty().sorted()
        assertTrue("faltan las fotos de prueba", files.size >= 60)

        var top1 = 0
        var top3 = 0
        var slowest = 0L
        files.forEach { file ->
            val expected = labels.getValue(file.substringBeforeLast('_'))
            val bytes = assets.open("breeds/$file").use { it.readBytes() }
            val started = System.nanoTime()
            val result = classifier.classify(PetImage(bytes), null)
            slowest = maxOf(slowest, (System.nanoTime() - started) / 1_000_000)
            val ranked = (result as? ClassificationResult.Suggestions)?.items.orEmpty()
                .sortedByDescending { it.confidence }.map { it.breed }
            if (ranked.firstOrNull() == expected) top1++
            if (expected in ranked.take(3)) top3++
            Log.i("BreedAccuracy", "$file esperado=$expected obtenido=${ranked.take(3)}")
        }
        Log.i("BreedAccuracy", "RESULTADO fotos=${files.size} top1=$top1 top3=$top3 maxMs=$slowest")
        assertTrue("top-3 $top3/${files.size}", top3 * 100 >= files.size * MIN_TOP3_PERCENT)
        assertTrue("la inferencia mas lenta tardo $slowest ms", slowest < MAX_MS)
    }

    private companion object {
        const val MIN_TOP3_PERCENT = 70
        const val MAX_MS = 3_000
    }
}
