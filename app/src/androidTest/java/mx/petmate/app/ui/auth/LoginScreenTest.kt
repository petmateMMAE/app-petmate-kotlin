package mx.petmate.app.ui.auth

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import mx.petmate.app.domain.push.DeviceRegistration
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.LoginUseCase
import mx.petmate.app.domain.usecase.ValidateCredentialsUseCase
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla de login con el ViewModel y el caso de uso reales y un repositorio de prueba (spec 002, T-014). */
@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private class FakeAuth(val answer: suspend () -> AppResult<User>) : AuthRepository {
        val logins = mutableListOf<LoginCredentials>()
        override val sessionState: Flow<SessionState> = emptyFlow()
        override suspend fun login(credentials: LoginCredentials): AppResult<User> {
            logins += credentials
            return answer()
        }
        override suspend fun restoreSession() = Unit
        override suspend fun register(data: RegisterData): AppResult<User> = TODO()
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

    private val noDevices = object : DeviceRegistration {
        override suspend fun register() = Unit
        override suspend fun unregister() = Unit
    }

    private val user = User("u1", "Eduardo", "eduardo@gmail.com")

    private fun show(repo: FakeAuth, onSignedIn: () -> Unit = {}) {
        val viewModel = LoginViewModel(LoginUseCase(repo, ValidateCredentialsUseCase(), noDevices))
        compose.setContent {
            PetMateEdelTheme {
                LoginScreen(onSignedIn = onSignedIn, onGoToRegister = {}, onBackClick = {}, viewModel = viewModel)
            }
        }
    }

    private fun fill(email: String, password: String) {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(email)
        compose.onAllNodes(hasSetTextAction())[1].performTextInput(password)
    }

    @Test
    fun con_credenciales_validas_entra_y_manda_el_correo_sin_espacios() {
        val repo = FakeAuth { AppResult.Success(user) }
        var signedIn = 0
        show(repo) { signedIn++ }

        fill(" eduardo@gmail.com ", "secreto123")
        compose.onNodeWithText(text(R.string.login_submit)).performClick()

        compose.waitUntil(5_000) { signedIn > 0 }
        assertEquals("eduardo@gmail.com", repo.logins.single().email)
    }

    @Test
    fun sin_correo_ni_contrasena_no_llama_al_servidor_y_pide_los_datos() {
        val repo = FakeAuth { AppResult.Success(user) }
        show(repo)

        compose.onNodeWithText(text(R.string.login_submit)).performClick()
        compose.waitForIdle()

        assertEquals(0, repo.logins.size)
        compose.onAllNodes(
            androidx.compose.ui.test.hasText(text(R.string.error_required))
        ).fetchSemanticsNodes().isNotEmpty()
            .also { assertEquals(true, it) }
    }

    @Test
    fun credenciales_invalidas_muestran_un_mensaje_y_no_entran() {
        val repo = FakeAuth { AppResult.Failure(AppError.Unauthorized) }
        var signedIn = 0
        show(repo) { signedIn++ }

        fill("eduardo@gmail.com", "mala-clave")
        compose.onNodeWithText(text(R.string.login_submit)).performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodes(
                androidx.compose.ui.test.hasText(text(R.string.error_unauthorized))
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, signedIn)
    }

    @Test
    fun sin_red_muestra_un_error_comprensible_y_la_pantalla_sigue_usable() {
        val repo = FakeAuth { AppResult.Failure(AppError.Network) }
        show(repo)

        fill("eduardo@gmail.com", "secreto123")
        compose.onNodeWithText(text(R.string.login_submit)).performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodes(
                androidx.compose.ui.test.hasText(text(R.string.error_network))
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodes(hasSetTextAction())[0].assertIsEnabled()
    }

    @Test
    fun con_un_servidor_lento_la_pantalla_pasa_a_cargando_y_no_manda_dos_veces() {
        val gate = CompletableDeferred<AppResult<User>>()
        val repo = FakeAuth { gate.await() }
        show(repo)

        fill("eduardo@gmail.com", "secreto123")
        compose.onNodeWithText(text(R.string.login_submit)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.login_submit)).assertDoesNotExist()
        assertEquals(1, repo.logins.size)
        gate.complete(AppResult.Failure(AppError.Network))
    }
}
