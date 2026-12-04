package mx.petmate.app.ui.pets

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import mx.petmate.app.domain.classifier.BreedClassifier
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.BreedSuggestion
import mx.petmate.app.domain.model.ClassificationResult
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.usecase.SuggestBreedUseCase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Estado de las sugerencias de raza en el alta (spec 018, T-006 y T-007). */
@OptIn(ExperimentalCoroutinesApi::class)
class BreedSuggestionViewModelTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `publica el resultado para la especie elegida`() {
        val dog = ClassificationResult.Suggestions(listOf(BreedSuggestion("Beagle", 0.9f)))
        val classifier = object : BreedClassifier {
            override suspend fun classify(image: PetImage, species: PetSpecies?) =
                if (species == PetSpecies.Dog) dog else ClassificationResult.ModelUnavailable
        }
        val viewModel = BreedSuggestionViewModel(SuggestBreedUseCase(classifier, 0.5f))

        viewModel.classify(byteArrayOf(1), PetSpecies.Dog)
        assertEquals(BreedSuggestionUiState(result = dog), viewModel.state.value)

        viewModel.classify(byteArrayOf(1), null)
        assertEquals(BreedSuggestionUiState(result = ClassificationResult.ModelUnavailable), viewModel.state.value)
    }
}
