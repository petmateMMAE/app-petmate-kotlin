package mx.petmate.app.ui.ajustes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.LoginCredentials
import mx.petmate.app.domain.model.RegisterData
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.model.UserProfile
import mx.petmate.app.domain.push.DeviceRegistration
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.domain.push.NotificationPreferences
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.repository.SettingsRepository
import mx.petmate.app.domain.usecase.LogoutUseCase
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cerrar sesion desde ajustes (spec 017, T-008, C-14).
 *
 * El criterio: cerrar sesion invoca el logout de 002 SIN reimplementarlo, y tras cerrar la app vuelve al grafo
 * de identidad. Se usa el `SettingsViewModel` y el `LogoutUseCase` REALES con dobles en los bordes (repositorios):
 * si la pantalla tuviera su propia version del cierre, estas pruebas no pasarian por la de 002.
 *
 * Lo de los dobles dentro de la prueba y no en una clase compartida es a proposito: `src/androidTest` no ve
 * `src/test/.../util`, y mockk no esta en el classpath instrumentado.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Before
    fun injectHilt() = hilt.inject()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Orden en que ocurrieron las cosas: lo que importa aqui es la secuencia. */
    private val eventos = mutableListOf<String>()

    private class FakeSettings : SettingsRepository {
        override fun observeNotificationPreferences(): Flow<NotificationPreferences> =
            flowOf(NotificationPreferences.DEFAULT)

        override suspend fun setNotification(category: NotificationCategory, on: Boolean) =
            NotificationPreferences.DEFAULT.with(category, on)
    }

    private inner class FakeAuth(private val resultado: AppResult<Unit>) : AuthRepository {
        override val sessionState: Flow<SessionState> = flowOf(SessionState.SignedOut)
        override suspend fun logout(): AppResult<Unit> {
            eventos += "logout"
            return resultado
        }

        override suspend fun restoreSession() = Unit
        override suspend fun register(data: RegisterData): AppResult<User> = error("no se usa")
        override suspend fun login(credentials: LoginCredentials): AppResult<User> = error("no se usa")
        override fun enterGuestMode() = Unit
        override fun exitGuestMode() = Unit
        override suspend fun loadProfile(): AppResult<UserProfile> = error("no se usa")
        override suspend fun updateName(name: String): AppResult<UserProfile> = error("no se usa")
        override fun expireSession() = Unit
        override suspend fun refreshSession(): AppResult<User> = error("no se usa")
        override fun setBusinessMode(enabled: Boolean) = Unit
        override fun isBusinessMode(): Boolean = false
    }

    private inner class FakeDevices : DeviceRegistration {
        override suspend fun register() {
            eventos += "alta_dispositivo"
        }
        override suspend fun unregister() {
            eventos += "baja_dispositivo"
        }
    }

    private var salidas = 0

    private fun mostrar(resultadoLogout: AppResult<Unit>) {
        val vm = SettingsViewModel(FakeSettings(), LogoutUseCase(FakeAuth(resultadoLogout), FakeDevices()))
        compose.setContent {
            PetMateEdelTheme {
                SettingsScreen(onBack = {}, onLoggedOut = { salidas++ }, onOpenLegal = {}, viewModel = vm)
            }
        }
    }

    private fun tocarCerrarSesion() {
        compose.onNodeWithText(context.getString(R.string.settings_log_out)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun cerrar_sesion_vuelve_al_grafo_de_identidad() {
        mostrar(AppResult.Success(Unit))

        tocarCerrarSesion()

        // La pantalla solo AVISA; navegar es de quien la llama. Que salga exactamente una vez evita un doble
        // salto al login si el estado se recompone.
        assertEquals(1, salidas)
    }

    @Test
    fun la_baja_del_dispositivo_va_antes_del_logout() {
        mostrar(AppResult.Success(Unit))

        tocarCerrarSesion()

        // devices/unregister necesita el access token y el logout borra la sesion: al reves, la peticion
        // saldria sin credencial y el telefono seguiria recibiendo notificaciones de la cuenta anterior.
        assertEquals(listOf("baja_dispositivo", "logout"), eventos)
    }

    @Test
    fun si_el_logout_falla_no_navega_y_avisa() {
        mostrar(AppResult.Failure(AppError.Unauthorized))

        tocarCerrarSesion()

        // Salir en silencio con la sesion todavia viva dejaria a la persona creyendo que cerro.
        assertEquals("No debe navegar si el cierre fallo.", 0, salidas)
        compose.onNodeWithText(context.getString(R.string.settings_error_logout)).assertIsDisplayed()
    }

    @Test
    fun el_logout_pasa_por_el_caso_de_uso_de_002() {
        mostrar(AppResult.Success(Unit))

        assertFalse("Antes de tocar no debe haber cerrado nada.", eventos.contains("logout"))
        tocarCerrarSesion()

        assertTrue("Debe haber pasado por AuthRepository.logout, el de 002.", eventos.contains("logout"))
    }
}
