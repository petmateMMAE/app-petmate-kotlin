package mx.petmate.app.ui.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.LoginCredentials
import mx.petmate.app.domain.model.RegisterData
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.model.UserProfile
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.RegisterUseCase
import mx.petmate.app.domain.usecase.ValidateCredentialsUseCase
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla de alta con el ViewModel y el caso de uso reales y un repositorio de prueba (spec 002, T-012). */
@RunWith(AndroidJUnit4::class)
class RegisterScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private class FakeAuth(val answer: suspend () -> AppResult<User>) : AuthRepository {
        val registers = mutableListOf<RegisterData>()
        override val sessionState: Flow<SessionState> = emptyFlow()
        override suspend fun register(data: RegisterData): AppResult<User> {
            registers += data
            return answer()
        }
        override suspend fun login(credentials: LoginCredentials): AppResult<User> = TODO()
        override suspend fun restoreSession() = Unit
        override suspend fun logout(): AppResult<Unit> = TODO()
        override fun enterGuestMode() = Unit
        override fun exitGuestMode() = Unit
        override suspend fun loadProfile(): AppResult<UserProfile> = TODO()
        override suspend fun updateName(name: String): AppResult<UserProfile> = TODO()
        override fun expireSession() = Unit
        override suspend fun refreshSession(): AppResult<User> = TODO()
        override fun setBusinessMode(enabled: Boolean) = Unit
        override fun isBusinessMode() = false
    }

    private val user = User("u1", "Mariana", "mariana@correo.com")

    private fun show(repo: FakeAuth, onSignedIn: () -> Unit = {}) {
        val viewModel = RegisterViewModel(
            RegisterUseCase(
                repo,
                ValidateCredentialsUseCase(),
                object : mx.petmate.app.domain.push.DeviceRegistration {
                    override suspend fun register() = Unit
                    override suspend fun unregister() = Unit
                }
            )
        )
        compose.setContent {
            PetMateEdelTheme {
                RegisterScreen(onSignedIn = onSignedIn, onGoToLogin = {}, onBackClick = {}, viewModel = viewModel)
            }
        }
    }

    private fun fill(accept: Boolean) {
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("Mariana")
        fields[1].performTextInput(" mariana@correo.com ")
        fields[2].performTextInput("Petmate12345")
        fields[3].performTextInput("Petmate12345")
        if (accept) compose.onNode(isToggleable()).performScrollTo().performClick()
    }

    private fun submit() = compose.onNodeWithText(text(R.string.register_submit)).performScrollTo().performClick()

    private fun waitForText(id: Int) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text(id))).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun el_aviso_de_privacidad_se_muestra_con_su_enlace() {
        show(FakeAuth { AppResult.Success(user) })

        compose.onNodeWithText(
            text(R.string.register_privacy_document),
            substring = true
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun con_los_datos_y_la_aceptacion_crea_la_cuenta_y_entra() {
        val repo = FakeAuth { AppResult.Success(user) }
        var signedIn = 0
        show(repo) { signedIn++ }

        fill(accept = true)
        submit()

        compose.waitUntil(5_000) { signedIn > 0 }
        val sent = repo.registers.single()
        assertEquals("mariana@correo.com", sent.email)
        assertTrue(sent.privacyAccepted)
    }

    @Test
    fun sin_aceptar_el_aviso_no_continua_y_no_llama_al_servidor() {
        val repo = FakeAuth { AppResult.Success(user) }
        var signedIn = 0
        show(repo) { signedIn++ }

        fill(accept = false)
        submit()

        waitForText(R.string.error_privacy_required)
        assertEquals(0, repo.registers.size)
        assertEquals(0, signedIn)
    }

    @Test
    fun un_correo_ya_registrado_dice_que_puede_entrar() {
        show(FakeAuth { AppResult.Failure(AppError.Server(409)) })

        fill(accept = true)
        submit()

        waitForText(R.string.error_email_taken)
    }

    @Test
    fun sin_red_muestra_un_error_comprensible() {
        show(FakeAuth { AppResult.Failure(AppError.Network) })

        fill(accept = true)
        submit()

        waitForText(R.string.error_network)
    }

    @Test
    fun con_un_servidor_lento_pasa_a_cargando_y_no_manda_dos_veces() {
        val gate = CompletableDeferred<AppResult<User>>()
        val repo = FakeAuth { gate.await() }
        show(repo)

        fill(accept = true)
        submit()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.register_submit)).assertDoesNotExist()
        assertEquals(1, repo.registers.size)
        gate.complete(AppResult.Failure(AppError.Network))
    }
}
