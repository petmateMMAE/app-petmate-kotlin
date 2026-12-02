package mx.petmate.app.ui.ajustes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
import mx.petmate.app.domain.repository.AccountRepository
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.DeleteAccountUseCase
import mx.petmate.app.domain.usecase.LocalDataWiper
import mx.petmate.app.domain.usecase.WipeLocalDataUseCase
import mx.petmate.app.ui.home.DeleteAccountScreen
import mx.petmate.app.ui.home.DeleteAccountViewModel
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Flujo real de eliminacion permanente de cuenta (spec 017, T-011, C-06 y C-09).
 */
@RunWith(AndroidJUnit4::class)
class DeleteAccountFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val eventos = mutableListOf<String>()
    private var salidas = 0

    private inner class FakeAccounts(private val resultado: AppResult<Unit>) : AccountRepository {
        override suspend fun deleteAccount(password: String): AppResult<Unit> {
            eventos += "servidor:$password"
            return resultado
        }
    }

    private inner class FakeWiper : LocalDataWiper {
        override suspend fun wipeAll() {
            eventos += "limpiar_local"
        }
    }

    private inner class FakeAuth : AuthRepository {
        override val sessionState: Flow<SessionState> = flowOf(SessionState.SignedOut)
        override suspend fun restoreSession() = Unit
        override suspend fun register(data: RegisterData): AppResult<User> = error("no se usa")
        override suspend fun login(credentials: LoginCredentials): AppResult<User> = error("no se usa")
        override suspend fun logout(): AppResult<Unit> = error("no se usa")
        override fun enterGuestMode() = Unit
        override fun exitGuestMode() = Unit
        override suspend fun loadProfile(): AppResult<UserProfile> = error("no se usa")
        override suspend fun updateName(name: String): AppResult<UserProfile> = error("no se usa")
        override fun expireSession() {
            eventos += "cerrar_sesion"
        }

        override suspend fun refreshSession(): AppResult<User> = error("no se usa")
        override fun setBusinessMode(enabled: Boolean) = Unit
        override fun isBusinessMode(): Boolean = false
    }

    private fun mostrar(resultado: AppResult<Unit>) {
        val useCase = DeleteAccountUseCase(
            accounts = FakeAccounts(resultado),
            wipeLocalData = WipeLocalDataUseCase(FakeWiper()),
            authRepository = FakeAuth(),
        )
        val vm = DeleteAccountViewModel(useCase)
        compose.setContent {
            PetMateEdelTheme {
                DeleteAccountScreen(
                    onBackClick = {},
                    onDeleted = { salidas++ },
                    viewModel = vm,
                )
            }
        }
    }

    @Test
    fun C06_enumera_lo_que_se_borra_y_dice_que_no_se_puede_deshacer() {
        mostrar(AppResult.Success(Unit))

        compose.onNodeWithText(context.getString(R.string.delete_lead_immediate)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.delete_item_account)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.delete_item_pets)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.delete_item_qr)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.delete_item_business)).assertIsDisplayed()
        compose.onNodeWithText("petmate.mx", substring = true).assertDoesNotExist()
    }

    @Test
    fun C09_confirmar_borra_en_servidor_limpia_datos_y_cierra_sesion() {
        mostrar(AppResult.Success(Unit))

        compose.onNode(hasSetTextAction())
            .performScrollTo()
            .performTextInput("mi-clave-1234")
        compose.onNodeWithText(context.getString(R.string.delete_confirm))
            .performScrollTo()
            .performClick()

        compose.onNodeWithText(context.getString(R.string.delete_confirm_dialog_title)).assertIsDisplayed()
        assertTrue("Antes de confirmar en el dialogo no debe llamar al servidor.", eventos.isEmpty())

        compose.onNodeWithText(context.getString(R.string.delete_confirm_dialog_action)).performClick()
        compose.waitForIdle()

        assertEquals(listOf("servidor:mi-clave-1234", "limpiar_local", "cerrar_sesion"), eventos)
        assertEquals(1, salidas)
    }

    @Test
    fun C09_contrasena_incorrecta_muestra_aviso_y_mantiene_la_sesion_y_datos() {
        mostrar(AppResult.Failure(AppError.Server(403)))

        compose.onNode(hasSetTextAction())
            .performScrollTo()
            .performTextInput("clave-mala")
        compose.onNodeWithText(context.getString(R.string.delete_confirm))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(context.getString(R.string.delete_confirm_dialog_action)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.delete_error_password)).assertIsDisplayed()
        assertFalse(eventos.contains("limpiar_local"))
        assertFalse(eventos.contains("cerrar_sesion"))
        assertEquals(0, salidas)
    }
}
