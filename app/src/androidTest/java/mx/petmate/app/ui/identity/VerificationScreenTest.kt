package mx.petmate.app.ui.identity

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.VerificationRepository
import mx.petmate.app.domain.usecase.ResendCodeUseCase
import mx.petmate.app.domain.usecase.VerifyEmailUseCase
import mx.petmate.app.ui.identity.verification.VerificationScreen
import mx.petmate.app.ui.identity.verification.VerificationTags
import mx.petmate.app.ui.identity.verification.VerificationViewModel
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Verificacion de correo (spec 002, T-013): ViewModel y casos de uso reales con un repositorio de prueba. */
@RunWith(AndroidJUnit4::class)
class VerificationScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private class Repo(var result: AppResult<Unit> = AppResult.Success(Unit)) : VerificationRepository {
        val codes = mutableListOf<String>()
        var resends = 0
        override suspend fun resend(): AppResult<Unit> {
            resends++
            return result
        }

        override suspend fun verify(code: String): AppResult<Unit> {
            codes += code
            return result
        }
    }

    private fun show(repo: Repo) = compose.setContent {
        PetMateEdelTheme {
            VerificationScreen(
                onBackClick = {},
                viewModel = VerificationViewModel(VerifyEmailUseCase(repo), ResendCodeUseCase(repo))
            )
        }
    }

    @Test
    fun un_codigo_correcto_muestra_que_el_correo_quedo_verificado() {
        val repo = Repo()
        show(repo)

        compose.onAllNodes(hasSetTextAction())[0].performTextInput("123456")
        compose.onNodeWithText(text(R.string.verify_submit)).performClick()

        compose.waitUntil(5_000) { repo.codes.isNotEmpty() }
        compose.onNodeWithTag(VerificationTags.VERIFIED).assertIsDisplayed()
        assertEquals(listOf("123456"), repo.codes)
    }

    @Test
    fun un_codigo_incorrecto_o_vencido_no_verifica_y_avisa() {
        val repo = Repo(AppResult.Failure(AppError.Server(400)))
        show(repo)

        compose.onAllNodes(hasSetTextAction())[0].performTextInput("000000")
        compose.onNodeWithText(text(R.string.verify_submit)).performClick()

        compose.waitUntil(5_000) { repo.codes.isNotEmpty() }
        compose.onNodeWithText(text(R.string.verify_error_code)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.verify_submit)).assertIsDisplayed()
    }

    @Test
    fun reenviar_avisa_y_el_limite_del_servidor_se_muestra() {
        val repo = Repo()
        show(repo)

        compose.onNodeWithText(text(R.string.verify_resend)).performClick()
        compose.waitUntil(5_000) { repo.resends == 1 }
        compose.onNodeWithTag(VerificationTags.RESENT).assertIsDisplayed()

        repo.result = AppResult.Failure(AppError.Server(429))
        compose.onNodeWithText(text(R.string.verify_resend)).performClick()
        compose.onNodeWithText(text(R.string.verify_error_throttled)).assertIsDisplayed()
    }
}
