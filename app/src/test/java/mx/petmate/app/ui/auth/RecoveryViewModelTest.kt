package mx.petmate.app.ui.auth

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.RecoverAccessUseCase
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Pantalla de recuperacion (spec 002, T-015). */
class RecoveryViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val repository = mockk<AuthRepository>()
    private val vm = RecoveryViewModel(RecoverAccessUseCase(repository))

    @Test
    fun `aceptado muestra el aviso generico`() = runTest {
        coEvery { repository.requestPasswordReset(any()) } returns AppResult.Success(Unit)
        vm.onEmail("nadie@correo.com")

        vm.send()

        assertTrue(vm.state.value.isSent)
    }

    @Test
    fun `el limite y el correo mal escrito se explican`() = runTest {
        coEvery { repository.requestPasswordReset(any()) } returns AppResult.Failure(AppError.Server(429))
        vm.onEmail("ana@correo.com")
        vm.send()
        assertEquals(R.string.recovery_too_many, vm.state.value.error)

        vm.onEmail("ana")
        vm.send()
        assertEquals(R.string.recovery_invalid_email, vm.state.value.error)
    }
}
