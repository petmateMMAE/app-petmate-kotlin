package mx.petmate.app.ui.home

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.usecase.DeleteAccountUseCase
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Pantalla de eliminacion permanente de cuenta (spec 017, T-011). */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteAccountViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val deleteAccountUseCase: DeleteAccountUseCase = mockk()

    @Test
    fun `sin contrasena marca error de campo y no abre confirmacion`() = runTest(dispatcher) {
        val vm = DeleteAccountViewModel(deleteAccountUseCase)

        vm.requestConfirmation()

        assertFalse(vm.state.value.showConfirmDialog)
        assertEquals(UiText.Resource(R.string.delete_error_empty), vm.state.value.passwordError)
        coVerify(exactly = 0) { deleteAccountUseCase(any()) }
    }

    @Test
    fun `confirmar con contrasena valida ejecuta la baja y marca deleted`() = runTest(dispatcher) {
        coEvery { deleteAccountUseCase("secreta-1234") } returns AppResult.Success(Unit)
        val vm = DeleteAccountViewModel(deleteAccountUseCase)

        vm.onPasswordChanged("secreta-1234")
        vm.requestConfirmation()
        assertTrue(vm.state.value.showConfirmDialog)

        vm.confirmDeletion()
        advanceUntilIdle()

        assertFalse(vm.state.value.showConfirmDialog)
        assertFalse(vm.state.value.isDeleting)
        assertTrue(vm.state.value.deleted)
        assertNull(vm.state.value.passwordError)
        assertNull(vm.state.value.generalError)
        coVerify(exactly = 1) { deleteAccountUseCase("secreta-1234") }
    }

    @Test
    fun `contrasena incorrecta 403 marca error en el campo y no borra`() = runTest(dispatcher) {
        coEvery { deleteAccountUseCase("mal-pass") } returns AppResult.Failure(AppError.Server(403))
        val vm = DeleteAccountViewModel(deleteAccountUseCase)

        vm.onPasswordChanged("mal-pass")
        vm.confirmDeletion()
        advanceUntilIdle()

        assertFalse(vm.state.value.deleted)
        assertEquals(UiText.Resource(R.string.delete_error_password), vm.state.value.passwordError)
        assertNull(vm.state.value.generalError)
    }

    @Test
    fun `429 y error de red muestran aviso general y bloquean doble toque`() = runTest(dispatcher) {
        val gate = CompletableDeferred<AppResult<Unit>>()
        coEvery { deleteAccountUseCase("secreta-1234") } coAnswers { gate.await() }
        val vm = DeleteAccountViewModel(deleteAccountUseCase)

        vm.onPasswordChanged("secreta-1234")
        vm.confirmDeletion()
        assertTrue(vm.state.value.isDeleting)

        vm.confirmDeletion()
        gate.complete(AppResult.Failure(AppError.Server(429)))
        advanceUntilIdle()

        coVerify(exactly = 1) { deleteAccountUseCase("secreta-1234") }
        assertEquals(UiText.Resource(R.string.delete_error_throttled), vm.state.value.generalError)

        coEvery { deleteAccountUseCase("secreta-1234") } returns AppResult.Failure(AppError.Network)
        vm.confirmDeletion()
        advanceUntilIdle()

        assertEquals(UiText.Resource(R.string.delete_error_network), vm.state.value.generalError)
    }
}
