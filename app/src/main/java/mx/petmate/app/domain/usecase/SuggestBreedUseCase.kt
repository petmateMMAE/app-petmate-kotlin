package mx.petmate.app.domain.usecase

import mx.petmate.app.domain.classifier.BreedClassifier
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.ClassificationResult
import mx.petmate.app.domain.model.PetSpecies

/**
 * Sugiere razas a partir de una foto (spec 018, T-002): solo las que llegan a [threshold], de la mas segura a la
 * menos y no mas de [MAX_SUGGESTIONS]. El valor del umbral lo decide quien lo construye (pregunta Q-02, abierta).
 */
class SuggestBreedUseCase(private val classifier: BreedClassifier, private val threshold: Float) {

    suspend operator fun invoke(image: PetImage, species: PetSpecies?): ClassificationResult {
        val result = classifier.classify(image, species)
        if (result !is ClassificationResult.Suggestions) return result
        val best = result.items.filter { it.confidence >= threshold }
            .sortedByDescending { it.confidence }
            .take(MAX_SUGGESTIONS)
        return if (best.isEmpty()) ClassificationResult.NotIdentified else ClassificationResult.Suggestions(best)
    }

    companion object {
        const val MAX_SUGGESTIONS = 3
    }
}
