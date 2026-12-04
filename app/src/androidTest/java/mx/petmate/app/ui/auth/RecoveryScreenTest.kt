package mx.petmate.app.ui.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla de recuperacion (spec 002, T-015, C-17): el mismo aviso exista o no la cuenta. */
@RunWith(AndroidJUnit4::class)
class RecoveryScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(state: RecoveryUiState, onSubmit: () -> Unit = {}) {
        compose.setContent {
            PetMateEdelTheme {
                RecoveryContent(uiState = state, onEmailChange = {}, onSubmit = onSubmit, onBackClick = {})
            }
        }
    }

    @Test
    fun pide_el_correo_y_explica_que_llega_un_enlace() {
        show(RecoveryUiState())

        compose.onNodeWithText(context.getString(R.string.recovery_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.recovery_submit)).assertIsDisplayed()
        compose.onNodeWithTag(RecoveryTags.SENT).assertDoesNotExist()
    }

    @Test
    fun enviar_avisa_a_la_pantalla() {
        var envios = 0
        show(RecoveryUiState(email = "ana@correo.mx"), onSubmit = { envios += 1 })

        compose.onNodeWithText(context.getString(R.string.recovery_submit)).performClick()

        assertEquals(1, envios)
    }

    @Test
    fun el_aviso_de_enviado_es_condicional_y_no_nombra_la_cuenta() {
        show(RecoveryUiState(email = "alguien@correo.mx", isSent = true))

        compose.onNodeWithTag(RecoveryTags.SENT).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.recovery_sent)).assertIsDisplayed()
        // Redactado con "Si el correo esta registrado": no confirma ni niega la cuenta.
        assertEquals(true, context.getString(R.string.recovery_sent).startsWith("Si el correo"))
    }

    @Test
    fun cuenta_existente_e_inexistente_pintan_la_misma_pantalla() {
        // El ViewModel produce el mismo estado para las dos (RecoveryViewModelTest); aqui, que ese
        // estado se dibuja con un solo texto y no hay otro aviso posible.
        show(RecoveryUiState(email = "x@correo.mx", isSent = true))

        compose.onNodeWithText(context.getString(R.string.recovery_sent)).assertIsDisplayed()
    }
}
