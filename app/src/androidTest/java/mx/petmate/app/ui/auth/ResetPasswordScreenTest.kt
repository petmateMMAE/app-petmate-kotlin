package mx.petmate.app.ui.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Ya tengo un codigo" (spec 002, T-015): codigo del correo y contrasena nueva. */
@RunWith(AndroidJUnit4::class)
class ResetPasswordScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(state: ResetPasswordUiState, onSubmit: () -> Unit = {}) {
        compose.setContent {
            PetMateEdelTheme {
                ResetPasswordContent(
                    uiState = state,
                    onCodeChange = {},
                    onPasswordChange = {},
                    onConfirmationChange = {},
                    onSubmit = onSubmit,
                    onBackClick = {}
                )
            }
        }
    }

    @Test
    fun pide_el_codigo_y_la_contrasena_nueva() {
        show(ResetPasswordUiState())

        compose.onNodeWithText(context.getString(R.string.reset_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.reset_code)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.reset_new_password)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.reset_confirm_password)).assertIsDisplayed()
        compose.onNodeWithTag(ResetPasswordTags.DONE).assertDoesNotExist()
    }

    @Test
    fun cambiar_avisa_a_la_pantalla() {
        var envios = 0
        show(ResetPasswordUiState(code = "T", password = "ClaveNueva2026x", confirmation = "ClaveNueva2026x")) {
            envios += 1
        }

        compose.onNodeWithText(context.getString(R.string.reset_submit)).performClick()

        assertEquals(1, envios)
    }

    @Test
    fun un_codigo_invalido_se_muestra_en_su_campo() {
        show(ResetPasswordUiState(codeError = UiText.Resource(R.string.reset_code_invalid)))

        compose.onNodeWithText(context.getString(R.string.reset_code_invalid)).assertIsDisplayed()
    }

    @Test
    fun al_terminar_muestra_el_aviso_de_listo() {
        show(ResetPasswordUiState(isDone = true))

        compose.onNodeWithTag(ResetPasswordTags.DONE).assertIsDisplayed()
    }
}
