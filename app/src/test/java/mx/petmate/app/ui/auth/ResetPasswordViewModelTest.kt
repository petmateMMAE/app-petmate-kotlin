package mx.petmate.app.ui.auth

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.RecoveryRepository
import mx.petmate.app.domain.usecase.ResetPasswordUseCase
import mx.petmate.app.domain.usecase.ValidateCredentialsUseCase
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** "Ya tengo un codigo": caso de uso y pantalla (spec 002, T-015). */
@OptIn(ExperimentalCoroutinesApi::class)
class ResetPasswordViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private class RepoFalso(var result: AppResult<Unit> = AppResult.Success(Unit)) : RecoveryRepository {
        val llamadas = mutableListOf<Pair<String, String>>()
        override suspend fun requestReset(email: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun resetPassword(token: String, newPassword: String): AppResult<Unit> {
            llamadas += token to newPassword
            return result
        }
    }

    private val repo = RepoFalso()
    private val vm = ResetPasswordViewModel(ResetPasswordUseCase(repo, ValidateCredentialsUseCase()))

    private fun llenar(code: String = "TOKEN-1", pass: String = "ClaveNueva2026x", confirm: String = pass) {
        vm.onCodeChanged(code)
        vm.onPasswordChanged(pass)
        vm.onConfirmationChanged(confirm)
    }

    @Test
    fun `sin codigo no llega al servidor y senala el campo`() = runTest {
        llenar(code = "  ")
        vm.onSubmit()
        advanceUntilIdle()

        assertTrue(repo.llamadas.isEmpty())
        assertNotNull(vm.uiState.value.codeError)
    }

    @Test
    fun `una contrasena corta no llega al servidor`() = runTest {
        llenar(pass = "corta")
        vm.onSubmit()
        advanceUntilIdle()

        assertTrue(repo.llamadas.isEmpty())
        assertNotNull(vm.uiState.value.passwordError)
    }

    @Test
    fun `si las contrasenas no coinciden no llega al servidor y senala la confirmacion`() = runTest {
        llenar(confirm = "OtraClave2026x")
        vm.onSubmit()
        advanceUntilIdle()

        assertTrue(repo.llamadas.isEmpty())
        assertNotNull(vm.uiState.value.confirmationError)
        assertNull(vm.uiState.value.passwordError)
    }

    @Test
    fun `manda el codigo sin espacios con la contrasena y termina`() = runTest {
        llenar(code = "  TOKEN-1 ")
        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(listOf("TOKEN-1" to "ClaveNueva2026x"), repo.llamadas)
        assertTrue(vm.uiState.value.isDone)
        assertFalse(vm.uiState.value.isSubmitting)
    }

    @Test
    fun `un 400 del servidor se muestra como codigo invalido o vencido`() = runTest {
        repo.result = AppResult.Failure(AppError.Server(400))
        llenar()
        vm.onSubmit()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.codeError)
        assertFalse(vm.uiState.value.isDone)
    }

    @Test
    fun `sin red el error es general y no marca el codigo`() = runTest {
        repo.result = AppResult.Failure(AppError.Network)
        llenar()
        vm.onSubmit()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.generalError)
        assertNull(vm.uiState.value.codeError)
    }
}
