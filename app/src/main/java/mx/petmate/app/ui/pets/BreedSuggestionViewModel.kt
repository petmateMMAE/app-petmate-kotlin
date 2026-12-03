package mx.petmate.app.ui.pets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mx.petmate.app.domain.classifier.PetImage
import mx.petmate.app.domain.model.ClassificationResult
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.usecase.SuggestBreedUseCase

data class BreedSuggestionUiState(val isLoading: Boolean = false, val result: ClassificationResult? = null)

/** Sugerencias de raza para la foto elegida en el alta (spec 018, T-006). */
@HiltViewModel
class BreedSuggestionViewModel @Inject constructor(private val suggest: SuggestBreedUseCase) : ViewModel() {

    private val _state = MutableStateFlow(BreedSuggestionUiState())
    val state: StateFlow<BreedSuggestionUiState> = _state.asStateFlow()

    private var job: Job? = null

    /** Una foto o especie nueva descarta la inferencia anterior. */
    fun classify(jpeg: ByteArray, species: PetSpecies?) {
        job?.cancel()
        _state.value = BreedSuggestionUiState(isLoading = true)
        job = viewModelScope.launch {
            _state.value = BreedSuggestionUiState(result = suggest(PetImage(jpeg), species))
        }
    }
}
