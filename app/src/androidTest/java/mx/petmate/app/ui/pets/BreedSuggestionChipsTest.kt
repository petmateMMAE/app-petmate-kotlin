package mx.petmate.app.ui.pets

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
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

    @Test
    fun una_foto_que_no_es_de_mascota_dice_no_identificada_sin_error() {
        val expected = InstrumentationRegistry.getInstrumentation().targetContext.getString(
            R.string.breed_not_identified
        )
        compose.setContent {
            PetMateEdelTheme {
                BreedSuggestionChips(BreedSuggestionUiState(result = ClassificationResult.NotIdentified)) {}
            }
        }

        compose.onNodeWithText(expected).assertExists()
    }

    @Test
    fun sin_modelo_no_se_ve_nada_y_no_estorba() {
        val notIdentified = InstrumentationRegistry.getInstrumentation().targetContext.getString(
            R.string.breed_not_identified
        )
        compose.setContent {
            PetMateEdelTheme {
                BreedSuggestionChips(BreedSuggestionUiState(result = ClassificationResult.ModelUnavailable)) {}
            }
        }

        compose.onNodeWithText(notIdentified).assertDoesNotExist()
        compose.onNodeWithText("Es una sugerencia", substring = true).assertDoesNotExist()
    }
}
