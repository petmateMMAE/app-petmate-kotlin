package mx.petmate.app.domain.usecase

import kotlinx.coroutines.test.runTest
import mx.petmate.app.domain.classifier.BreedClassifier
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.BreedSuggestion
import mx.petmate.app.domain.model.ClassificationResult
import mx.petmate.app.domain.model.PetSpecies
import org.junit.Assert.assertEquals
import org.junit.Test

/** Umbral y orden de las sugerencias de raza, con un clasificador doble (spec 018, T-002, C-02 y C-06). */
class SuggestBreedUseCaseTest {

    private val image = PetImage(byteArrayOf(1))

    private fun suggest(result: ClassificationResult) = SuggestBreedUseCase(
        object : BreedClassifier {
            override suspend fun classify(image: PetImage, species: PetSpecies?) = result
        },
        0.5f
    )

    private fun items(vararg confidences: Float) =
        ClassificationResult.Suggestions(confidences.mapIndexed { i, c -> BreedSuggestion("r$i", c) })

    @Test
    fun `de cinco sobre el umbral quedan las tres mas seguras, en orden`() = runTest {
        val result = suggest(items(0.6f, 0.9f, 0.7f, 0.8f, 0.55f))(image, null)

        assertEquals(
            listOf(0.9f, 0.8f, 0.7f),
            (result as ClassificationResult.Suggestions).items.map { it.confidence }
        )
    }

    @Test
    fun `todas por debajo es no identificada y justo en el umbral se sugiere`() = runTest {
        assertEquals(ClassificationResult.NotIdentified, suggest(items(0.49f, 0.1f))(image, null))

        val exact = suggest(items(0.5f))(image, null)

        assertEquals(1, (exact as ClassificationResult.Suggestions).items.size)
    }

    @Test
    fun `sin modelo se informa como tal`() = runTest {
        val result = suggest(ClassificationResult.ModelUnavailable)(image, null)

        assertEquals(ClassificationResult.ModelUnavailable, result)
    }
}
