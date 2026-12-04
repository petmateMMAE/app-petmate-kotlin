package mx.petmate.app.ui.home

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.usecase.DeleteAccountUseCase
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Errores de la baja de cuenta y cierre del dialogo (spec 017, T-011). */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteAccountViewModelErrorsTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val useCase: DeleteAccountUseCase = mockk()

    private fun fail(error: AppError, vm: DeleteAccountViewModel) {
        coEvery { useCase(any()) } returns AppResult.Failure(error)
        vm.onPasswordChanged("secreta-1234")
        vm.confirmDeletion()
    }

    @Test
    fun `cada error del servidor cae en el campo o en el aviso general que corresponde`() = runTest(dispatcher) {
        val cases = listOf(
            AppError.Server(403) to (UiText.Resource(R.string.delete_error_password) to null),
            AppError.Server(429) to (null to UiText.Resource(R.string.delete_error_throttled)),
            AppError.Server(500) to (null to UiText.Resource(R.string.delete_error_generic)),
            AppError.Network to (null to UiText.Resource(R.string.delete_error_network)),
            AppError.Timeout to (null to UiText.Resource(R.string.delete_error_network)),
            AppError.Validation("password", ValidationReason.REQUIRED) to
                (UiText.Resource(R.string.delete_error_empty) to null),
            AppError.Unauthorized to (null to UiText.Resource(R.string.delete_error_generic))
        )
        cases.forEach { (error, expected) ->
            val vm = DeleteAccountViewModel(useCase)
            fail(error, vm)
            advanceUntilIdle()

            assertEquals(error.toString(), expected.first, vm.state.value.passwordError)
            assertEquals(error.toString(), expected.second, vm.state.value.generalError)
            assertFalse(vm.state.value.isDeleting)
        }
    }

    @Test
    fun `confirmar con la contrasena en blanco no llama al servidor y marca el campo`() = runTest(dispatcher) {
        val vm = DeleteAccountViewModel(useCase)
        vm.onPasswordChanged("   ")

        vm.confirmDeletion()

        assertEquals(UiText.Resource(R.string.delete_error_empty), vm.state.value.passwordError)
        assertFalse(vm.state.value.isDeleting)
    }

    @Test
    fun `cancelar la confirmacion cierra el dialogo`() = runTest(dispatcher) {
        val vm = DeleteAccountViewModel(useCase)
        vm.onPasswordChanged("secreta-1234")
        vm.requestConfirmation()

        vm.dismissConfirmation()

        assertFalse(vm.state.value.showConfirmDialog)
        assertNull(vm.state.value.generalError)
    }
}
