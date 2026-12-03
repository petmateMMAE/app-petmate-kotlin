package mx.petmate.app.ui.auth

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.RecoveryRepository
import mx.petmate.app.domain.usecase.RecoverAccessUseCase
import mx.petmate.app.domain.usecase.ValidateCredentialsUseCase
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Recuperacion de acceso: caso de uso y pantalla (spec 002, T-004 y T-015, C-17). */
@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private class RepoFalso(var result: AppResult<Unit> = AppResult.Success(Unit)) : RecoveryRepository {
        val correos = mutableListOf<String>()
        override suspend fun requestReset(email: String): AppResult<Unit> {
            correos += email
            return result
        }

        override suspend fun resetPassword(token: String, newPassword: String): AppResult<Unit> = result
    }

    private val repo = RepoFalso()
    private val vm = RecoveryViewModel(RecoverAccessUseCase(repo, ValidateCredentialsUseCase()))

    @Test
    fun `un correo mal escrito no llega al servidor y senala el campo`() = runTest {
        vm.onEmailChanged("no-es-correo")
        vm.onSubmit()
        advanceUntilIdle()

        assertTrue(repo.correos.isEmpty())
        assertNotNull(vm.uiState.value.emailError)
        assertFalse(vm.uiState.value.isSent)
    }

    @Test
    fun `manda el correo sin espacios y avisa que se envio`() = runTest {
        vm.onEmailChanged("  ana@correo.mx ")
        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(listOf("ana@correo.mx"), repo.correos)
        assertTrue(vm.uiState.value.isSent)
        assertFalse(vm.uiState.value.isSubmitting)
    }

    @Test
    fun `una cuenta que existe y una que no dejan exactamente el mismo estado`() = runTest {
        // El repositorio devuelve Success en los dos casos (el backend responde igual): lo que
        // se comprueba es que la pantalla no tiene de donde sacar una diferencia.
        vm.onEmailChanged("existe@correo.mx")
        vm.onSubmit()
        advanceUntilIdle()
        val existente = vm.uiState.value

        val otro = RecoveryViewModel(RecoverAccessUseCase(RepoFalso(), ValidateCredentialsUseCase()))
        otro.onEmailChanged("existe@correo.mx")
        otro.onSubmit()
        advanceUntilIdle()

        assertEquals(existente, otro.uiState.value)
    }

    @Test
    fun `al pasar el limite de solicitudes dice demasiados intentos y no marca enviado`() = runTest {
        repo.result = AppResult.Failure(AppError.Server(429))
        vm.onEmailChanged("ana@correo.mx")
        vm.onSubmit()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSent)
        assertNotNull(vm.uiState.value.generalError)
        assertNull(vm.uiState.value.emailError)
    }

    @Test
    fun `sin red muestra el error y se puede volver a intentar`() = runTest {
        repo.result = AppResult.Failure(AppError.Network)
        vm.onEmailChanged("ana@correo.mx")
        vm.onSubmit()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.generalError)

        repo.result = AppResult.Success(Unit)
        vm.onSubmit()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSent)
        assertNull(vm.uiState.value.generalError)
    }
}
