package mx.petmate.app.ui.pets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import mx.petmate.app.R
import mx.petmate.app.domain.model.ClassificationResult

/** Clasifica la foto del alta y escribe en el campo de raza la sugerencia que se toque (spec 018, T-006). */
@Composable
fun BreedSuggestions(
    jpeg: ByteArray,
    form: PetFormViewModel = hiltViewModel(),
    viewModel: BreedSuggestionViewModel = hiltViewModel()
) {
    val species = form.uiState.collectAsStateWithLifecycle().value.species
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(jpeg, species) { viewModel.classify(jpeg, species) }
    BreedSuggestionChips(state, form::onBreed)
}

/** Sin modelo no se muestra nada y el alta sigue igual (T-007, D-05). */
@Composable
fun BreedSuggestionChips(state: BreedSuggestionUiState, onPick: (String) -> Unit) {
    Column(Modifier.padding(bottom = 12.dp)) {
        if (state.isLoading) CircularProgressIndicator(Modifier.size(24.dp))
        when (val result = state.result) {
            is ClassificationResult.Suggestions -> {
                result.items.forEach { suggestion ->
                    val percent = (suggestion.confidence * PERCENT).roundToInt()
                    SuggestionChip(
                        onClick = { onPick(suggestion.breed) },
                        label = { Text(stringResource(R.string.breed_suggestion_chip, suggestion.breed, percent)) }
                    )
                }
                SuggestionDisclaimer()
            }
            ClassificationResult.NotIdentified -> Text(stringResource(R.string.breed_not_identified))
            ClassificationResult.ModelUnavailable, null -> Unit
        }
    }
}

private const val PERCENT = 100
