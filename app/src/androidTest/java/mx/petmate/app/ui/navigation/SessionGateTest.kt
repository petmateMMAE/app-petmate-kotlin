package mx.petmate.app.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import mx.petmate.app.R
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.LoginCredentials
import mx.petmate.app.domain.model.RegisterData
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.model.UserProfile
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.ObserveSessionUseCase
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guarda de sesion del grafo de navegacion con el SessionViewModel real y un repositorio de prueba
 * (spec 002, T-016, C-07). No hay infraestructura de Hilt para pruebas: solo se recorre la rama
 * sin sesion; las ramas con sesion o demo montan pantallas que piden `hiltViewModel()`.
 */
@RunWith(AndroidJUnit4::class)
class SessionGateTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private class FakeAuth(initial: SessionState, val restore: suspend () -> Unit = {}) : AuthRepository {
        val state = MutableStateFlow(initial)
        var restores = 0
        override val sessionState: Flow<SessionState> = state
        override suspend fun restoreSession() {
            restores++
            restore()
        }
        override suspend fun register(data: RegisterData): AppResult<User> = TODO()
        override suspend fun login(credentials: LoginCredentials): AppResult<User> = TODO()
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

    private fun show(repo: FakeAuth) = compose.setContent {
        PetMateEdelTheme {
            PetMateNavHost(viewModel = SessionViewModel(ObserveSessionUseCase(repo), repo))
        }
    }

    private fun present(id: Int) = compose.onAllNodes(hasText(text(id))).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun al_arrancar_restaura_la_sesion_una_sola_vez() {
        val repo = FakeAuth(SessionState.Checking)
        show(repo)
        compose.waitForIdle()

        assertEquals(1, repo.restores)
    }

    @Test
    fun mientras_se_revisa_la_sesion_solo_se_ve_la_carga_sin_login_ni_boton_de_empezar() {
        val gate = CompletableDeferred<Unit>()
        show(FakeAuth(SessionState.Checking) { gate.await() })
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.splash_tagline)).assertIsDisplayed()
        assertEquals(false, present(R.string.splash_tap_to_start))
        assertEquals(false, present(R.string.welcome_login))
        assertEquals(false, present(R.string.welcome_register))
        gate.complete(Unit)
    }

    @Test
    fun una_sesion_ausente_pasa_de_la_carga_a_la_bienvenida_sin_mostrar_el_login_antes() {
        val repo = FakeAuth(SessionState.Checking)
        show(repo)
        compose.waitForIdle()
        assertEquals(false, present(R.string.welcome_login))

        repo.state.value = SessionState.SignedOut
        compose.onNodeWithText(text(R.string.splash_tap_to_start)).assertIsDisplayed()
        assertEquals(false, present(R.string.welcome_login))

        compose.onNodeWithText(text(R.string.splash_tap_to_start)).performClick()
        compose.waitUntil(5_000) { present(R.string.welcome_login) }
        compose.onNodeWithText(text(R.string.welcome_login)).assertExists()
        assertEquals(false, present(R.string.splash_tap_to_start))
    }

    @Test
    fun sin_sesion_guardada_arranca_directo_en_el_grafo_de_identidad() {
        show(FakeAuth(SessionState.SignedOut))

        compose.onNodeWithText(text(R.string.splash_tap_to_start)).assertIsDisplayed()
    }
}
