package mx.petmate.app.ui.consulta

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Parte clinica y receta de la consulta (spec 014, T-011 y T-012), con el estado real del formulario. */
@RunWith(AndroidJUnit4::class)
class ConsultationSectionsTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private var state by mutableStateOf(ConsultationUiState())

    private fun showClinical() = compose.setContent {
        PetMateEdelTheme {
            ClinicalSection(
                state = state,
                onReason = { state = state.copy(reason = it) },
                onDiagnosis = { state = state.copy(diagnosis = it) },
                onWeight = { state = state.copy(weightKg = it) }
            )
        }
    }

    private fun showPrescription() = compose.setContent {
        PetMateEdelTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PrescriptionSection(
                    state = state,
                    onAdd = { state = state.copy(medications = state.medications + MedicationDraft()) },
                    onChange = { i, med ->
                        state =
                            state.copy(medications = state.medications.mapIndexed { n, m -> if (n == i) med else m })
                    },
                    onRemove = { i ->
                        state = state.copy(medications = state.medications.filterIndexed { n, _ -> n != i })
                    }
                )
            }
        }
    }

    @Test
    fun la_parte_clinica_pide_motivo_diagnostico_y_peso_y_lo_escrito_llega_al_estado() {
        showClinical()

        compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Vomito")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("Gastritis")
        compose.onAllNodes(hasSetTextAction())[2].performTextInput("12,5")

        assertEquals("Vomito", state.reason)
        assertEquals("Gastritis", state.diagnosis)
        assertEquals("12,5", state.weightKg)
    }

    @Test
    fun la_seccion_clinica_se_pliega_y_se_vuelve_a_abrir() {
        showClinical()
        compose.onNodeWithText(text(R.string.consultation_clinical_open)).performClick()

        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText(text(R.string.consultation_clinical_closed)).performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
    }

    @Test
    fun un_error_de_peso_se_muestra_y_no_deja_la_seccion_plegada() {
        showClinical()
        compose.onNodeWithText(text(R.string.consultation_clinical_open)).performClick()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)

        state = state.copy(
            fieldErrors = mapOf(
                "weightKg" to UiText.Resource(R.string.veterinary_error_weight_range, listOf("0.1", "200.0"))
            )
        )

        compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
        compose.onNodeWithText(text(R.string.veterinary_error_weight_range, "0.1", "200.0")).assertIsDisplayed()
    }

    @Test
    fun una_receta_vacia_es_valida_y_ofrece_agregar() {
        showPrescription()

        compose.onNodeWithText(text(R.string.consultation_prescription_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.consultation_add_medication)).assertIsDisplayed()
    }

    @Test
    fun tres_medicamentos_se_agregan_se_editan_y_al_quitar_el_segundo_quedan_los_correctos() {
        showPrescription()
        repeat(3) {
            compose.onNodeWithText(text(R.string.consultation_add_medication)).performScrollTo().performClick()
        }

        compose.onNodeWithText(text(R.string.consultation_medication, 1)).assertExists()
        compose.onNodeWithText(text(R.string.consultation_medication, 3)).assertExists()
        // Cinco campos por medicamento: nombre, dosis, frecuencia, duracion e indicaciones.
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(15)
        listOf("A", "B", "C").forEachIndexed { i, name ->
            compose.onAllNodes(hasSetTextAction())[i * 5].performScrollTo().performTextInput(name)
        }
        assertEquals(listOf("A", "B", "C"), state.medications.map { it.name })

        compose.onAllNodesWithText(text(R.string.consultation_remove))[1].performScrollTo().performClick()

        assertEquals(listOf("A", "C"), state.medications.map { it.name })
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(10)
        compose.onNodeWithText(text(R.string.consultation_medication, 3)).assertDoesNotExist()
    }
}
