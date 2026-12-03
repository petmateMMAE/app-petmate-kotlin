package mx.petmate.app.ui.pets

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mx.petmate.app.domain.model.BreedSuggestion
import mx.petmate.app.domain.model.ClassificationResult
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Las sugerencias se tocan y avisan que lo son (spec 018, T-006 y T-007). */
class BreedSuggestionChipsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tocarUnaSugerenciaEntregaLaRazaYSeAvisaQueEsSugerencia() {
        var picked = ""
        val result = ClassificationResult.Suggestions(listOf(BreedSuggestion("Beagle", 0.87f)))
        val state = BreedSuggestionUiState(result = result)
        compose.setContent {
            PetMateEdelTheme {
                BreedSuggestionChips(state) { picked = it }
            }
        }

        compose.onNodeWithText("Beagle (87 %)").performClick()

        compose.onNodeWithText("Es una sugerencia", substring = true).assertExists()
        assertEquals("Beagle", picked)
    }
}
